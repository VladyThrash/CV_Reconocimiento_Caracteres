# Sistema Cliente-Servidor de Aprendizaje Visual y Reconocimiento de Caracteres

Sistema distribuido que permite capturar caracteres manuscritos o impresos mediante la cámara de un dispositivo móvil, reconocerlos en tiempo real en un servidor centralizado mediante Visión Computacional e Inteligencia Artificial (`YOLOv8s-cls`), y desplegar información sobre la pantalla.

## Estructura del Repositorio

```text
proyecto-aprendizaje-visual/
├── cliente-movil/          # Captura de cámara nativa y renderizado de interfaz/AR (OpenGL)
├── servidor-backend/       # API REST/WebSockets y orquestación entre IA y base de datos
├── base-datos/             # Esquemas SQL/NoSQL para persistencia y consulta
├── pipeline-ia/            # Módulo de Visión Computacional e IA (CASIA-HWDB + YOLOv8s-cls)
│   ├── data/               # Extracción de archivos y generación de dataset sin duplicación en disco
│   ├── train/              # Entrenamiento optimizado para 6 GB VRAM / 16 GB RAM
│   └── test/               # Preprocesamiento de cámara móvil, blind tests e inferencia limpia
├── docs/                   # Documentación técnica y diagramas de arquitectura
└── README.md
```

## Resumen de Módulos

* **`pipeline-ia/`**: Pipeline completo de reconocimiento óptico de caracteres manuscritos (7,356 clases). Incluye extracción de tinta adaptativa para fotos de celular, entrenamiento del clasificador e inferencia unitaria lista para producción. *(Ver `pipeline-ia/README.md` para detalles de ejecución).*
* **`servidor-backend/`**: Servicio central en Linux que recibe los fotogramas del cliente, invoca la inferencia en `pipeline-ia/` y consulta la información lexicográfica del carácter detectado.
* **`base-datos/`**: Capa de persistencia (SQL/NoSQL) de los caracteres, diccionario y progreso del usuario.
* **`cliente-movil/`**: Aplicación móvil ligera encargada de enviar fotogramas al servidor y renderizar los resultados superpuestos en tiempo real.
