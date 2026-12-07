# Módulos del modelo (autor: Vladimir Yépez Contreras)

`pipeline_produccion.py` e `inferencia_produccion.py` vienen de la carpeta `pipeline_ia/test/` del repositorio
<https://github.com/VladyThrash/CV_Reconocimiento_Caracteres> (contenido del commit `c74c7af`, hoy en `7f7d9e0`).

- `inferencia_produccion.py`: sin cambios.
- `pipeline_produccion.py`: copia de `Entrenamiento\test\`, el entorno donde se entrenó `best.pt`. Frente al commit
  anterior agrega la traducción de 10 etiquetas escritas con palabras (`asterisk`, `colon`, `question_mark`, etc.)
  a su símbolo. El archivo reemplazado quedó como `pipeline_produccion.py.anterior`.

Para actualizarlos, vuelve a copiar esos dos archivos aquí y ejecuta las pruebas de `servidor/pruebas`.
`servidor/trazo.py` replica la selección de componentes de `crop_and_center_character`; si esa función cambia,
hay que actualizar `trazo.py` (la prueba `test_caja_coincide_con_el_recorte` lo detecta).
