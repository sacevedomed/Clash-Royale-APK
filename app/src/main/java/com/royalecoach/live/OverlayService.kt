package com.royalecoach.live

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import com.royalecoach.MainActivity
import com.royalecoach.Prefs
import com.royalecoach.R
import com.royalecoach.core.CardKnowledge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Servicio que mantiene la burbuja encima de Clash Royale y, si lo permites,
 * lee la pantalla (MediaProjection) para seguir el reloj de la partida.
 */
class OverlayService : Service() {

    companion object {
        private const val ACTION_MANUAL = "com.royalecoach.MANUAL"
        private const val ACTION_CAPTURE = "com.royalecoach.CAPTURE"
        private const val ACTION_STOP = "com.royalecoach.STOP"
        private const val EXTRA_RESULT_CODE = "resultCode"
        private const val EXTRA_DATA = "data"
        private const val CHANNEL_ID = "live"
        private const val NOTIFICATION_ID = 1
        /** Lado largo máximo de la imagen analizada (más pequeño = menos batería). */
        private const val MAX_CAPTURE_SIDE = 1280
        private const val FRAME_INTERVAL_MS = 330L

        fun startManual(context: Context) {
            context.startForegroundService(Intent(context, OverlayService::class.java).setAction(ACTION_MANUAL))
        }

        fun startCapture(context: Context, resultCode: Int, data: Intent) {
            context.startForegroundService(
                Intent(context, OverlayService::class.java)
                    .setAction(ACTION_CAPTURE)
                    .putExtra(EXTRA_RESULT_CODE, resultCode)
                    .putExtra(EXTRA_DATA, data)
            )
        }

        fun stop(context: Context) {
            context.startService(Intent(context, OverlayService::class.java).setAction(ACTION_STOP))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlay: OverlayController? = null

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var analyzerThread: HandlerThread? = null
    private var analyzerHandler: Handler? = null
    private var analyzer: ScreenAnalyzer? = null
    private var lastFrameMs = 0L
    private var captureSize = Triple(0, 0, 0)

    private val ticker = object : Runnable {
        override fun run() {
            LiveEngine.tick()
            mainHandler.postDelayed(this, 500)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CAPTURE -> {
                // En Android 14+ hay que pasar a primer plano ANTES de pedir la proyección.
                startInForeground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
                val code = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                val data = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
                           else @Suppress("DEPRECATION") intent.getParcelableExtra<Intent>(EXTRA_DATA)
                if (data != null) startCapture(code, data)
                LiveEngine.start(withCapture = projection != null)
            }
            else -> {
                startInForeground(
                    if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
                )
                LiveEngine.start(withCapture = projection != null)
            }
        }
        showOverlay()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopCapture()
        mainHandler.removeCallbacks(ticker)
        overlay?.remove()
        overlay = null
        scope.cancel()
        LiveEngine.stop()
        super.onDestroy()
    }

    // MARK: - Burbuja

    private fun showOverlay() {
        if (overlay != null) return
        val prefs = Prefs(this)
        LiveEngine.myDeck = prefs.myDeck
        val catalog = prefs.catalog()
        LiveEngine.costs = catalog.mapNotNull { c -> c.cost?.let { c.name to it } }.toMap()
        val cards = if (catalog.isNotEmpty()) catalog.map { it.name to it.cost }
                    else CardKnowledge.knownNames.map { it to CardKnowledge.cost(it) }

        overlay = OverlayController(this, cards, onClose = { stopSelf() }).also { it.show() }
        scope.launch { LiveEngine.state.collectLatest { overlay?.update(it) } }
        mainHandler.post(ticker)
    }

    // MARK: - Lectura de pantalla

    private fun startCapture(resultCode: Int, data: Intent) {
        stopCapture()
        val mpm = getSystemService(MediaProjectionManager::class.java)
        val mp = runCatching { mpm.getMediaProjection(resultCode, data) }.getOrNull() ?: return
        projection = mp
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                mainHandler.post {
                    stopCapture()
                    LiveEngine.setCapturing(false)
                }
            }
        }, mainHandler)

        val thread = HandlerThread("royalecoach-frames").also { it.start() }
        analyzerThread = thread
        val handler = Handler(thread.looper)
        analyzerHandler = handler
        analyzer = ScreenAnalyzer(this, Prefs(this).saveCalibration)

        val (w, h, dpi) = computeCaptureSize()
        captureSize = Triple(w, h, dpi)
        val reader = newReader(w, h, handler)
        imageReader = reader
        virtualDisplay = mp.createVirtualDisplay(
            "RoyaleCoach", w, h, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface, null, handler,
        )
    }

    private fun newReader(w: Int, h: Int, handler: Handler): ImageReader =
        ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2).apply {
            setOnImageAvailableListener({ onImage(it) }, handler)
        }

    private fun onImage(reader: ImageReader) {
        val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return
        var bitmap: Bitmap? = null
        try {
            val now = System.currentTimeMillis()
            if (now - lastFrameMs < FRAME_INTERVAL_MS) return
            lastFrameMs = now
            bitmap = image.toBitmap()
        } finally {
            image.close()
        }
        bitmap?.let {
            analyzer?.analyze(it)
            it.recycle()
        }
    }

    private fun Image.toBitmap(): Bitmap {
        val plane = planes[0]
        val pixelStride = plane.pixelStride
        val rowPadding = plane.rowStride - pixelStride * width
        val padded = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888)
        padded.copyPixelsFromBuffer(plane.buffer)
        if (rowPadding == 0) return padded
        val cropped = Bitmap.createBitmap(padded, 0, 0, width, height)
        padded.recycle()
        return cropped
    }

    private fun computeCaptureSize(): Triple<Int, Int, Int> {
        val bounds = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val scale = MAX_CAPTURE_SIDE.toFloat() / max(bounds.width(), bounds.height())
        val s = if (scale < 1f) scale else 1f
        val dpi = (resources.displayMetrics.densityDpi * s).roundToInt()
        return Triple((bounds.width() * s).roundToInt(), (bounds.height() * s).roundToInt(), dpi)
    }

    /** Al girar la tablet, se ajusta el tamaño de la captura. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val vd = virtualDisplay ?: return
        val handler = analyzerHandler ?: return
        val size = computeCaptureSize()
        if (size == captureSize) return
        captureSize = size
        val (w, h, dpi) = size
        val old = imageReader
        val reader = newReader(w, h, handler)
        imageReader = reader
        vd.resize(w, h, dpi)
        vd.surface = reader.surface
        old?.close()
    }

    private fun stopCapture() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        projection?.stop()
        projection = null
        analyzer?.close()
        analyzer = null
        analyzerThread?.quitSafely()
        analyzerThread = null
        analyzerHandler = null
    }

    // MARK: - Notificación obligatoria del servicio

    private fun startInForeground(type: Int) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Partida en vivo", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Royale Coach activo")
            .setContentText("Burbuja de partida encima de Clash Royale")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null as Icon?, "Detener", stop).build())
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification, type)
    }
}
