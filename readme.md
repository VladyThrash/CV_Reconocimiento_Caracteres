# HanziGuard AR: Protocolo Cortafuegos

Proyecto integrador (Inteligencia Artificial, Graficación, Bases de Datos Avanzadas y Móviles): visor de realidad
aumentada para Android que reconoce caracteres chinos manuscritos con la cámara. En construcción: se sube por módulos.

| Carpeta | Contenido | Estado |
| --- | --- | --- |
| `pipeline_ia/` | Extracción del dataset, entrenamiento (YOLOv8s-cls) y preprocesamiento de cámara | Subido |
| `servidor/` | API de inferencia (FastAPI) y consulta de fichas | Pendiente |
| `base_datos/` | MongoDB con las fichas y los trazos de los caracteres | Pendiente |
| `android/` | App en Kotlin: cámara, interfaz, villano 3D y reglas del juego | Pendiente |
| `herramientas/` | Programa original del villano en C con OpenGL | Pendiente |

El pipeline del modelo está documentado en [pipeline_ia/readme.md](pipeline_ia/readme.md).