# HanziGuard AR: Protocolo Cortafuegos

Visor de realidad aumentada para Android que reconoce caracteres chinos con la cámara mientras un
"Intruso Virtual" (el villano 3D) interfiere con el sistema.

Integrantes: Orlando Madrigal Lagunes y Vladimir Yépez Contreras (Ingeniería Informática, FIEE - UV).

## Arquitectura (cliente-servidor)

```text
 Teléfono Android (android/)                      Computadora (servidor/)
 ┌───────────────────────────────┐   HTTP        ┌──────────────────────────────────┐
 │ CameraX ─► OpenGL ES (fondo)  │   JPEG de la  │ FastAPI /reconocer /salud        │
 │ Retícula ─► recorte ──────────┼──────────────►│ preprocesamiento (OpenCV)        │
 │ Caja, lectura, HUD (Compose)  │◄──────────────┼ YOLOv8s-cls (best.pt)            │
 │ Villano 3D + reglas del juego │     JSON      │ caja del trazo + 5 candidatos    │
 │ Historia y ficha del carácter │◄──────────────┼ /caracter/{c} ─► MongoDB         │
 │ Modelo 3D de los trazos       │◄──────────────┼ /trazos/{c}   ─► MongoDB         │
 └───────────────────────────────┘               └──────────────────────────────────┘
```

El modelo no se ejecuta en el teléfono, como establece la propuesta.

| Carpeta | Contenido |
| --- | --- |
| `android/` | Proyecto de Android Studio (Kotlin, Jetpack Compose, CameraX, OpenGL ES 3.0) |
| `servidor/` | API de inferencia en Python; `modelo/` son los módulos de Vladimir (ver `modelo/LEEME.md`) |
| `base_datos/` | MongoDB con las fichas de los caracteres (ver `base_datos/LEEME.md`) |
| `herramientas/` | Programa OpenGL original del villano y script que genera sus recursos para Android |

## Qué corresponde a cada materia

| Materia | Dónde está | Qué se entrega |
| --- | --- | --- |
| Inteligencia Artificial (visión) | `pipeline_ia/`, `servidor/` | Extracción del dataset, entrenamiento de YOLOv8s-cls, preprocesamiento de cámara y API de inferencia |
| Graficación | `herramientas/`, `android/.../gl`, `cine`, `trazos` | Villano 3D en OpenGL (programa original en C y su versión OpenGL ES), cinemática de inicio y modelo 3D del orden de trazos |
| Bases de Datos Avanzadas | `base_datos/`, `servidor/diccionario.py` | MongoDB con las fichas y los trazos de los caracteres (roles, esquema, índices y agregaciones) |
| Móviles | `android/` | App en Kotlin: cámara, interfaz, reglas del juego y comunicación con el servidor |

## Puesta en marcha

### 1. Modelo

Copia `best.pt` en `servidor/pesos/`. **Sin ese archivo** la app localiza trazos (caja delimitadora) pero no
reconoce caracteres, muestra `SIN MODELO` y las intrusiones no causan daño.

### 2. Servidor

Requiere Python 3.10 o superior. En PowerShell, desde la raíz del proyecto:

```powershell
.\servidor\iniciar_servidor.ps1
```

La primera vez crea el entorno virtual si no existe. Al arrancar imprime las direcciones que puede usar la app.
Si PowerShell bloquea el script:

```powershell
powershell -ExecutionPolicy Bypass -File .\servidor\iniciar_servidor.ps1
```

### 3. Base de datos

Con Docker Desktop abierto, y después de haber arrancado el servidor al menos una vez (crea el entorno de Python):

```powershell
powershell -ExecutionPolicy Bypass -File .\base_datos\iniciar_base.ps1
```

Si el entorno ya existía antes de añadir la base, instala lo nuevo:

```powershell
.\servidor\.venv\Scripts\python.exe -m pip install -r servidor\requirements.txt
```

Sin la base, la app reconoce igual pero no muestra pinyin, significado ni trazos.

El orden de trazos sale de `base_datos/datos/makemeahanzi_trazos/graphics.txt` (ver [base_datos/LEEME.md](base_datos/LEEME.md)).

### 4. App

Abre la carpeta `android/` en Android Studio, espera la sincronización de Gradle y pulsa **Run**.
Acepta los permisos de cámara y (Android 17 o superior) de dispositivos en la red local.

| Dónde corre la app | Dirección en *Ajustes* |
| --- | --- |
| Emulador | `http://10.0.2.2:8000` (predeterminada) |
| Teléfono por USB | `http://127.0.0.1:8000` (predeterminada), después de `adb reverse tcp:8000 tcp:8000` |
| Teléfono por Wi-Fi | `http://IP-de-la-computadora:8000`, ambos en la misma red |

Para el teléfono por USB, activa la depuración USB y ejecuta:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -d reverse tcp:8000 tcp:8000
```

`-d` elige el teléfono conectado por USB aunque el emulador esté abierto.

Por Wi-Fi, Windows puede pedir que permitas a Python en el firewall (red privada). El servidor no tiene
autenticación ni cifrado: úsalo solo en redes de confianza.

## Uso

La app abre con la **historia** (110 segundos, con pausa, reinicio y salida) y al terminar pasa al escáner.
En el menú se puede repetir (**Iniciar historia**) o saltar directo al juego (**Jugar directo**).

1. En el escáner, centra un carácter manuscrito dentro del marco, sin que toque los bordes.
2. La caja marca el trazo; con dos lecturas seguidas de al menos 45 % de confianza queda *fijado* y aparece su
   ficha: pinyin, significado, radical y partes.
3. Si hay datos de trazos, el carácter aparece en 3D y se escribe en orden. Se puede **repetir** o **cerrar**; se retira solo 6 s después de completarse. El botón **▶ 3D** de la ficha lo vuelve a mostrar.
4. Durante una intrusión, escanea el carácter que exige antes de 30 s. Tres aciertos neutralizan al intruso.
5. El menú de pausa (`II`) permite **provocar una intrusión** para demostraciones.

El modelo se entrenó con escritura a mano (CASIA-HWDB): usa pluma o plumón oscuro sobre papel blanco **liso**.
Las rayas o cuadrícula del papel estropean la lectura.

## El modelo 3D de los trazos

`trazos/Geometria.kt` convierte el contorno SVG de cada trazo en una cara triangulada (recorte de orejas) con
paredes laterales, y asigna a cada vértice su avance sobre el recorrido del trazo. El shader de
`gl/TrazosRenderer.kt` oculta lo que aún no se ha escrito: pendientes en guía tenue, el actual en ámbar,
terminados en cian y el carácter completo en verde.

Mientras el modelo está en pantalla no se escanea y no puede empezar una intrusión; al cerrarlo quedan al
menos 5 s antes de la siguiente. Durante una intrusión solo se muestra la ficha.

## La cinemática

| Acto | Duración | Qué pasa |
| --- | --- | --- |
| El Archivo | 24 s | Grúa sobre los caracteres; el héroe entra caminando |
| La intrusión | 24 s | Primer plano del héroe, alarma, ojos en la oscuridad y aparece el Intruso |
| El robo | 24 s | Contrapicado; el Intruso se lleva el carácter 妈 |
| El cortafuegos | 20 s | El héroe levanta un escudo y rechaza el ataque |
| Tu misión | 18 s | El Archivo se recompone y la cámara entra en él |

El guion (fotogramas clave y subtítulos) está en `cine/Guion.kt`; `cine/Reproductor.kt` es el reloj a 60 cuadros
por segundo, con los actos en una cola e interpolación entre fotogramas. `gl/Decorado.kt` arma el piso, las torres
y el héroe con un solo cubo; el héroe es una jerarquía con pila de matrices. La malla del rostro interpola sus
vértices al cambiar de gesto y baja la mandíbula al hablar. Los subtítulos y títulos son una capa 2D sobre la escena
en perspectiva, y los lee la voz del teléfono (`ui/Voces.kt`). Con teclado, la tecla `P` pausa.

## El villano: de OpenGL/GLUT a OpenGL ES

| Programa original | App |
| --- | --- |
| `glBegin`/`glEnd`, `GL_LIGHT0`, materiales | Buffers de vértices y shaders GLSL ES 3.00 con la misma iluminación Blinn-Phong |
| `aplicar_estado`, `cambiar_expresion` | `AnimadorRostro` (6 expresiones con transición suave) |
| `dibujarNuca`, `dibujarCapucha` | `GeometriaVillano` |
| `glutBitmapCharacter` (lluvia de código) | `CodeRain` con atlas de glifos |
| Flechas, ratón, teclas `1`-`6`, `l`, `t`, `h`, `g` | Pantalla *El Intruso*: arrastrar, pellizcar y botones |
| (nuevo) | Holograma, alámbrico por coordenadas baricéntricas e interferencia (*glitch*) |

Si cambias la malla o la textura en `herramientas/villano_original/`, regenera los recursos:

```powershell
python herramientas\extraer_malla.py
```

## Pruebas

Servidor:

```powershell
cd servidor; .\.venv\Scripts\python.exe -m pytest pruebas
```

App (incluye la comparación de la geometría del villano contra la salida del programa en C):

```powershell
cd android; .\gradlew.bat testDebugUnitTest
```

## Créditos y licencias

- **Modelo de reconocimiento** (`pipeline_ia/`, `servidor/modelo/`): Vladimir Yépez Contreras, entrenado con
  [CASIA-HWDB](https://nlpr.ia.ac.cn/databases/handwriting/Home.html) (uso académico) y
  [Ultralytics YOLOv8](https://github.com/ultralytics/ultralytics) (AGPL-3.0). El dataset y los pesos no se
  incluyen en el repositorio.
- **Diccionario y orden de trazos**: [Make Me a Hanzi](https://github.com/skishore/makemeahanzi).
  `dictionary.txt` es LGPL 3 o posterior; `graphics.txt` (derivado de las fuentes Arphic) usa la Arphic Public
  License y se descarga con `base_datos/descargar_trazos.ps1`.
- Los significados en español de `base_datos/datos/significados_es.txt` son traducciones automáticas sin revisar.