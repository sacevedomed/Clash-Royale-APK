package com.royalecoach.live

import android.content.Context
import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.royalecoach.core.MatchClock
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Analiza un cuadro de la pantalla (se llama desde un hilo de fondo):
 *  1. Lee el reloj de la partida en la franja superior con ML Kit (sin internet).
 *  2. Cada pocos segundos guarda una captura para calibrar la detección de cartas.
 *
 * La detección automática de las cartas del rival se agregará cuando tengamos capturas
 * reales de tu tablet; mientras tanto las cartas se marcan en la burbuja.
 */
class ScreenAnalyzer(private val context: Context, private val saveCalibration: Boolean) {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private var lastCalibrationMs = 0L

    companion object {
        /** Parte superior de la pantalla donde está el reloj. */
        const val TOP_BAND = 0.16f
        const val MAX_CALIBRATION_FRAMES = 80
        const val CALIBRATION_INTERVAL_MS = 3_000L

        fun calibrationDir(context: Context): File =
            File(context.getExternalFilesDir(null), "calibration").apply { mkdirs() }
    }

    fun analyze(frame: Bitmap) {
        val bandHeight = (frame.height * TOP_BAND).toInt().coerceAtLeast(1)
        val band = Bitmap.createBitmap(frame, 0, 0, frame.width, bandHeight)
        val clock = try {
            val text = Tasks.await(recognizer.process(InputImage.fromBitmap(band, 0)), 2, TimeUnit.SECONDS)
            text.textBlocks.asSequence()
                .flatMap { it.lines.asSequence() }
                .map { it.text }
                .firstOrNull { MatchClock.remainingSeconds(it) != null }
        } catch (e: Exception) {
            null
        }
        LiveEngine.onFrame(clock)

        val now = System.currentTimeMillis()
        if (saveCalibration && now - lastCalibrationMs >= CALIBRATION_INTERVAL_MS) {
            lastCalibrationMs = now
            saveCalibrationFrame(frame)
        }
        if (band !== frame) band.recycle()
    }

    private fun saveCalibrationFrame(frame: Bitmap) {
        val dir = calibrationDir(context)
        val count = dir.listFiles()?.size ?: 0
        if (count >= MAX_CALIBRATION_FRAMES) return
        runCatching {
            File(dir, "frame-${System.currentTimeMillis()}.jpg").outputStream().use {
                frame.compress(Bitmap.CompressFormat.JPEG, 70, it)
            }
            LiveEngine.onCalibrationFrameSaved()
        }
    }

    fun close() = recognizer.close()
}
