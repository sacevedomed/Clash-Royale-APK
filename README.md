# Royale Coach

App de iPhone que te ayuda a mejorar en Clash Royale **antes, durante y después** de cada partida.
Lee datos de la API oficial de Clash Royale y, si lo activas, analiza la imagen de tu pantalla mientras juegas.
No modifica el juego ni toca la pantalla por ti.

> Primero iOS. La versión Android (con burbuja flotante) vendrá después y reutilizará la misma lógica.

## Qué hace

| Momento | Qué ves | De dónde sale |
|---|---|---|
| **Antes** | Tu mazo, elixir medio, arquetipo, puntuación, qué le falta (defensa aérea, hechizos...), plan de juego y qué cartas mejorar primero | API oficial (`/players`) |
| **Durante** | Elixir estimado del rival, cartas que ya jugó, su mano probable, la próxima carta y consejos en la **Dynamic Island** | Grabación de pantalla (ReplayKit) + Vision |
| **Después** | % de victorias, cartas que más te ganan, contra qué tipo de mazo pierdes, y cómo jugarle a cada rival | API oficial (`/battlelog`) |

También hay un **modo manual**: tocas las cartas que juega el rival y la app calcula su elixir y su mano. Sirve para practicar y como respaldo.

## Estructura

```
Packages/RoyaleCore/      Lógica pura (API, análisis de mazos, historial, rastreador del rival) + pruebas
App/                      App de iPhone (SwiftUI): pestañas Antes / Durante / Después / Ajustes
BroadcastExtension/       Extensión que recibe la pantalla mientras juegas y la analiza
LiveActivityWidget/       Lo que se ve en la Dynamic Island y en la pantalla bloqueada
Shared/                   Código compartido entre la app y las extensiones
project.yml               Definición del proyecto de Xcode (XcodeGen)
.github/workflows/ios.yml Compila y prueba todo en una Mac de GitHub en cada cambio
```

## Paso 1: API key (una sola vez)

1. Entra a <https://developer.clashroyale.com> → **My Account** → **Create New Key**.
2. Nombre: `royale-coach`. En **IP addresses** escribe: `45.79.218.79`
   (es el proxy de RoyaleAPI; así la key funciona aunque tu teléfono cambie de red).
3. Copia la key y pégala en la app, en **Ajustes**. Se guarda cifrada en tu iPhone.

## Paso 2: Compilar e instalar en tu iPhone

Cada cambio se compila automáticamente en GitHub (pestaña **Actions**). Para instalarla en un iPhone real,
Apple exige firmarla. Tienes dos opciones:

**A. Con una Mac (gratis):**
1. Instala Xcode desde la App Store y luego, en Terminal: `brew install xcodegen`.
2. En la carpeta del proyecto: `xcodegen generate` y abre `RoyaleCoach.xcodeproj`.
3. En Xcode → *Settings → Accounts* agrega tu Apple ID.
4. En cada uno de los 3 targets → *Signing & Capabilities* → elige tu *Team*. Si Xcode se queja del
   bundle id o del App Group, cambia `com.royalecoach` por algo tuyo (ej. `com.tunombre.royalecoach`)
   en `project.yml` y en `SharedStore.swift` / `MatchActivityAttributes.swift`.
5. Conecta el iPhone por cable y dale a ▶︎. Con Apple ID gratis la app dura 7 días.

**B. Sin Mac (cuenta Apple Developer, 99 USD/año):** se configura GitHub Actions para firmar y subir a
TestFlight. Requiere crear certificados en tu cuenta de Apple; está pendiente.

## Paso 3: Usarla durante la partida

1. En la pestaña **Durante**, toca **Mostrar en Dynamic Island**.
2. Toca el botón de grabación, elige **Royale Coach** → **Iniciar transmisión**.
3. Abre Clash Royale y juega.

### Estado del reconocimiento automático
- ✅ Lectura del reloj de la partida (OCR) → elixir estimado del rival y fases de doble/triple elixir.
- 🟡 Detección automática de las cartas del rival: el código está listo, pero **hay que calibrar las zonas
  de la pantalla con capturas reales** de tu iPhone. Viene apagada. La extensión guarda capturas en
  **Durante → Calibración** para hacerlo.

## Aviso

Este contenido no está afiliado, respaldado, patrocinado ni aprobado específicamente por Supercell,
y Supercell no se hace responsable de él. Usar herramientas de terceros durante la partida puede ir
contra las reglas de Supercell; úsalo bajo tu responsabilidad.
