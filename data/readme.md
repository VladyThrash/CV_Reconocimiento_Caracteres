# Módulo de Preparación de Datos (`data/`)

Pipeline encargado de descomprimir los archivos originales de **CASIA-HWDB**, normalizar cada glifo manuscrito bajo un estándar geométrico uniforme y estructurar el dataset tanto para detección como para clasificación (`YOLOv8-cls`) sin duplicar espacio en disco.

## Estructura de Directorios

```text
data/
├── raw_zips/                   # (Entrada) Archivos .zip originales de CASIA-HWDB
├── raw_gnt/                    # (Generado) Archivos .gnt descomprimidos
├── dataset_yolo_completo/      # (Generado) Imágenes 64×64, etiquetas .txt y data.yaml
├── dataset_cls/                # (Generado) Estructura por carpetas de clase vía hard links
├── extraer_generar_dataset.py
├── crear_dataset_cls.py
└── readme.md
```

## Descripción de los Scripts

1. **`extraer_generar_dataset.py`**
   - Descomprime los paquetes `.zip` ubicados en `raw_zips/` marcando cada archivo procesado para evitar extracciones repetidas.
   - Lee los registros binarios `.gnt` en *streaming* (bajo consumo de RAM) y decodifica las etiquetas directamente en **`gb18030`** para prevenir problemas de codificación (*mojibake*).
   - Recorta los bordes vacíos de cada carácter, lo centra en un lienzo cuadrado blanco con **18% de margen** y lo escala a **`64×64` px**.
   - Genera las imágenes `.png`, sus descriptores normalizados `[cls_id, x_center, y_center, width, height]` y el archivo `data.yaml`, aplicando una partición estratificada **90% `train` / 10% `val`** (o respetando los prefijos `trn`/`tst` si existen en el nombre del `.gnt`).

2. **`crear_dataset_cls.py`**
   - Transforma `dataset_yolo_completo/` al formato de directorios por clase (`train/<clase>/` y `val/<clase>/`) requerido por `YOLOv8-cls`.
   - Utiliza enlaces duros del sistema de archivos (**`os.link`**), creando toda la estructura en segundos con **0 bytes adicionales** ocupados en el SSD.
   - Traduce caracteres incompatibles con rutas de Linux (`/` $\rightarrow$ `SLASH`, `\` $\rightarrow$ `BACKSLASH`, `.` $\rightarrow$ `DOT`, `..` $\rightarrow$ `DOUBLE_DOT`).

## Orden de Ejecución

1. Coloca los archivos `.zip` de CASIA-HWDB dentro de la carpeta `data/raw_zips/`.
2. Ejecuta ambos scripts en orden secuencial desde el directorio `data/`:

```bash
cd data
python 01_extraer_y_generar_yolo.py
python 02_crear_dataset_cls.py
```

Al finalizar, la ruta `data/dataset_cls/` quedará lista para alimentar los scripts de entrenamiento en `train/`.