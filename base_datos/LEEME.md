# Base de datos de caracteres (MongoDB)

Guarda la ficha que la app muestra al fijar un carácter (pinyin, significado, radical y componentes) y el
orden de sus trazos para el modelo 3D.

## Arranque

Con Docker Desktop abierto, desde la raíz del proyecto:

```powershell
powershell -ExecutionPolicy Bypass -File .\base_datos\iniciar_base.ps1
```

La primera vez genera `base_datos\.env` con contraseñas aleatorias, levanta MongoDB 8.0 en un contenedor
(`hanziguard-mongo`, accesible solo desde esta computadora) y carga los datos. Se puede repetir sin duplicar nada.
Requiere el entorno del servidor (`servidor\.venv`) con `pip install -r servidor\requirements.txt`.

El contenedor vuelve a arrancar solo cuando se abre Docker Desktop. Si la base está apagada, la app sigue
reconociendo caracteres y avisa que la ficha no está disponible.

`.env` no se sube al repositorio. Si se borra pero el volumen de Docker sigue existiendo, la contraseña de
administrador ya no coincidirá.

## Diseño

Base `hanziguard`, colección `caracteres`, un documento por carácter (`_id` es el carácter):
`pinyin`, `significado_es`, `traduccion` (`automatica` o `revisada`), `definicion_en`, `radical`,
`descomposicion`, `componentes`, `etimologia`, `en_modelo`.

Colección `trazos` (`_id` es el carácter): `contornos`, el contorno SVG de cada trazo, y `medianas`, su
recorrido; ambos en orden de escritura.

- Validación de esquema (`$jsonSchema`) e índices en `radical`, `componentes` y `pinyin`.
- La ficha es una agregación con `$lookup` para traer los datos del radical y de los componentes.
- Roles propios: `lectorCaracteres` (solo `find`, en `caracteres` y `trazos`) para `hg_servidor`, que usa el
  servidor, y `editorCaracteres` (altas, bajas, cambios y consultas en `caracteres`) para `hg_editor`.

## Datos y licencias

- `datos/makemeahanzi/dictionary.txt`: proyecto [Make Me a Hanzi](https://github.com/skishore/makemeahanzi),
  derivado de Unihan y CJKlib, licencia **LGPL v3 o posterior**. Hay que citarlo en la entrega.
- `datos/makemeahanzi_trazos/graphics.txt` (30.8 MB, no se sube al repositorio: `descargar_trazos.ps1` lo baja):
  mismo proyecto, derivado de las fuentes Arphic PL KaitiM
  GB y UKai, **Arphic Public License**. La licencia está junto al archivo (`ARPHICPL.TXT`) y debe acompañarlo
  siempre; hay que citarlo en la entrega. El archivo no se modifica. Al cargarlo en MongoDB (desde el
  2026-12-04) solo cambian los nombres de los campos (`strokes` → `contornos`, `medians` → `medianas`,
  `character` → `_id`); la geometría es la original. Tiene trazos para 6864 de los 7185 hanzi del modelo
  (95.5 %).
- `datos/significados_es.txt`: 555 significados en español **generados con IA y sin revisar**; la app lo indica.
  El resto de los caracteres muestra la definición en inglés.
- `datos/vocabulario_modelo.txt`: los 7185 hanzi que puede reconocer el modelo. El diccionario tiene pinyin
  para 6864 de ellos (95.5 %).

Para corregir una traducción, edita `significados_es.txt` y vuelve a ejecutar `iniciar_base.ps1`. Los documentos
marcados en la base como `traduccion: "revisada"` no se sobrescriben.

La fuente a veces da una sola lectura y sin tono (por ejemplo, 子 aparece como "zi" y no "zǐ"): conviene
revisar el pinyin de los caracteres que se vayan a mostrar en la presentación.
