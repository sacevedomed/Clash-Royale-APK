# Royale Coach (Android)

App para Android que te ayuda a mejorar en Clash Royale **antes, durante y después** de cada partida.
Hecha y probada para Galaxy Tab S10 Lite (Android 16, One UI 8.5). Funciona desde Android 11.

No modifica el juego ni toca la pantalla por ti: lee datos de la API oficial de Clash Royale y,
si lo activas, la imagen de tu pantalla.

## Qué hace

| Momento | Qué ves | De dónde sale |
|---|---|---|
| **Antes** | Tu mazo, elixir medio, tipo de mazo, puntuación, qué le falta (defensa aérea, hechizos...), plan de juego y qué cartas mejorar primero | API oficial |
| **Durante** | **Burbuja flotante encima del juego** con el elixir estimado del rival, su mano probable, la siguiente carta y consejos | Lectura del reloj en pantalla + las cartas que marcas en la burbuja |
| **Después** | % de victorias, cartas que más te ganan, contra qué tipo de mazo pierdes y cómo jugarle a cada rival | API oficial (historial de batallas) |

## Instalar en la tablet

1. En la tablet abre **github.com/sacevedomed/Clash-Royale-APK/releases**.
2. Descarga **RoyaleCoach.apk** de la versión más reciente.
3. Ábrelo. Android te pedirá permitir instalar apps desde el navegador: actívalo y vuelve.
4. Toca **Instalar**. Si aparece Play Protect, elige **Instalar de todas formas**
   (avisa porque la app no viene de la Play Store).

## Configurar (una sola vez)

1. Entra a <https://developer.clashroyale.com> → **My Account** → **Create New Key**.
   En **IP addresses** escribe `45.79.218.79` (es el proxy de RoyaleAPI; así funciona aunque cambies de wifi).
2. Abre la app → **Ajustes** → pega la key → **Guardar y cargar mi perfil**.
3. Pestaña **Durante** → da los permisos de **mostrar sobre otras apps** y **notificaciones**.

## Jugar con la burbuja

- **Iniciar con lectura de pantalla**: Android pregunta qué compartir; elige la pantalla completa o solo Clash Royale.
  La app lee el reloj de la partida y calcula el elixir del rival en tiempo real.
- **Solo burbuja**: sin captura de pantalla; el reloj empieza cuando tocas «Nueva».
- En la burbuja: «+ Carta» cuando el rival juega algo nuevo, toca una carta de la lista si la repite,
  «Deshacer» si te equivocas, «Nueva» al empezar otra partida, «—» para minimizarla.

### Estado del reconocimiento automático
- ✅ Lectura del reloj de la partida (ML Kit, sin internet).
- 🟡 Detección automática de las cartas del rival: pendiente. Hace falta calibrarla con capturas reales
  de tu tablet (Durante → Calibración → Compartir). Mientras tanto las cartas se marcan en la burbuja.

## Proyecto

```
core/   Lógica en Kotlin puro: API, análisis de mazo e historial, rastreador del rival + pruebas
app/    App Android (Jetpack Compose) + burbuja flotante + lectura de pantalla
.github/workflows/android.yml   Prueba, compila y publica el APK en cada cambio
```

## Aviso

Este contenido no está afiliado, respaldado, patrocinado ni aprobado específicamente por Supercell,
y Supercell no se hace responsable de él. Usar herramientas de terceros durante la partida puede ir
contra las reglas de Supercell; úsalo bajo tu responsabilidad.
