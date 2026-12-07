package mx.uv.fiee.hanziguard.gl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Lluvia de código alrededor del villano (como `dibujarLluvia` del original). OpenGL ES no
 * tiene `glutBitmapCharacter`, así que cada carácter es un cuadro texturizado desde un atlas
 * de glifos generado al arrancar.
 */
class CodeRain {
    private val columnaX = FloatArray(COLUMNAS)
    private val columnaY = FloatArray(COLUMNAS)
    private val columnaZ = FloatArray(COLUMNAS)
    private val velocidad = FloatArray(COLUMNAS)
    private val texto = Array(COLUMNAS) { IntArray(LARGO) { Random.nextInt(CARACTERES.length) } }

    private val programa = ShaderProgram(VERTICES, FRAGMENTOS)
    private val atlas = crearAtlas()
    private val datos = FloatArray(COLUMNAS * LARGO * 6 * PASO)
    private val buffer = bufferDeFlotantes(datos.size)
    private val centroMundo = FloatArray(4)
    private val centroVista = FloatArray(4)
    private var acumulado = 0f

    init {
        for (c in 0 until COLUMNAS) {
            val ang = 2f * Math.PI.toFloat() * c / COLUMNAS
            val radio = 2.8f + 0.9f * Random.nextFloat()
            columnaX[c] = radio * sin(ang)
            columnaZ[c] = radio * cos(ang)
            columnaY[c] = -3f + 7f * Random.nextFloat()
            velocidad[c] = 0.015f + 0.04f * Random.nextFloat()
        }
    }

    fun avanzar(segundos: Float) {
        // El original actualiza cada 16 ms; las velocidades están expresadas por paso
        acumulado = (acumulado + segundos).coerceAtMost(0.1f)
        while (acumulado >= PASO_TIEMPO) {
            acumulado -= PASO_TIEMPO
            for (c in 0 until COLUMNAS) {
                columnaY[c] -= velocidad[c]
                if (columnaY[c] < -6.5f) {
                    columnaY[c] = 3.5f + 3f * Random.nextFloat()
                    velocidad[c] = 0.015f + 0.04f * Random.nextFloat()
                }
                if (Random.nextInt(25) == 0) texto[c][Random.nextInt(LARGO)] = Random.nextInt(CARACTERES.length)
            }
        }
    }

    fun dibujar(proyeccion: FloatArray, vista: FloatArray, distanciaCamara: Float, alerta: Boolean, opacidad: Float) {
        var n = 0
        for (c in 0 until COLUMNAS) {
            val radio = sqrt(columnaX[c] * columnaX[c] + columnaZ[c] * columnaZ[c])
            val espacio = 0.03f * (distanciaCamara + radio)
            for (k in 0 until LARGO) {
                centroMundo[0] = columnaX[c]
                centroMundo[1] = columnaY[c] + k * espacio
                centroMundo[2] = columnaZ[c]
                centroMundo[3] = 1f
                Matrix.multiplyMV(centroVista, 0, vista, 0, centroMundo, 0)
                val profundidad = -centroVista[2]
                if (profundidad < 1f) continue

                val brillo = 1f - k.toFloat() / LARGO
                val principal = 0.15f + 0.85f * brillo
                val secundario = 0.1f * brillo
                val r: Float
                val g: Float
                val b: Float
                if (k == 0) {
                    r = if (alerta) 1f else 0.8f
                    g = if (alerta) 0.85f else 1f
                    b = 0.8f
                } else {
                    r = if (alerta) principal else 0f
                    g = if (alerta) secundario else principal
                    b = secundario
                }

                // Tamaño proporcional a la profundidad: se ven iguales en pantalla, como el bitmap original
                val medioAncho = 0.0056f * profundidad
                val medioAlto = 0.0090f * profundidad
                val glifo = texto[c][k]
                val u0 = (glifo % COLUMNAS_ATLAS).toFloat() / COLUMNAS_ATLAS
                val v0 = (glifo / COLUMNAS_ATLAS).toFloat() / FILAS_ATLAS
                val u1 = u0 + 1f / COLUMNAS_ATLAS
                val v1 = v0 + 1f / FILAS_ATLAS

                for (esquina in ESQUINAS) {
                    datos[n++] = centroVista[0] + if (esquina[0] == 0) -medioAncho else medioAncho
                    datos[n++] = centroVista[1] + if (esquina[1] == 0) -medioAlto else medioAlto
                    datos[n++] = centroVista[2]
                    datos[n++] = if (esquina[0] == 0) u0 else u1
                    datos[n++] = if (esquina[1] == 0) v1 else v0
                    datos[n++] = r
                    datos[n++] = g
                    datos[n++] = b
                }
            }
        }
        buffer.position(0)
        buffer.put(datos, 0, n)

        programa.usar()
        GLES30.glUniformMatrix4fv(programa.uniforme("uProyeccion"), 1, false, proyeccion, 0)
        GLES30.glUniform1f(programa.uniforme("uOpacidad"), opacidad)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlas)
        GLES30.glUniform1i(programa.uniforme("uAtlas"), 0)

        // Se prueba contra la profundidad (la cabeza tapa la lluvia) pero no se escribe
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(false)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        val posicion = programa.atributo("aPosicion")
        val uv = programa.atributo("aUV")
        val color = programa.atributo("aColor")
        buffer.enlazarAtributo(posicion, 3, 0, PASO)
        buffer.enlazarAtributo(uv, 2, 3, PASO)
        buffer.enlazarAtributo(color, 3, 5, PASO)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, n / PASO)
        for (a in intArrayOf(posicion, uv, color)) GLES30.glDisableVertexAttribArray(a)
        GLES30.glDepthMask(true)
    }

    private fun crearAtlas(): Int {
        val bitmap = Bitmap.createBitmap(COLUMNAS_ATLAS * CELDA_ANCHO, FILAS_ATLAS * CELDA_ALTO, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(bitmap)
        val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = CELDA_ALTO * 0.78f
            textAlign = Paint.Align.CENTER
        }
        CARACTERES.forEachIndexed { i, ch ->
            val x = (i % COLUMNAS_ATLAS) * CELDA_ANCHO + CELDA_ANCHO / 2f
            val y = (i / COLUMNAS_ATLAS) * CELDA_ALTO + CELDA_ALTO * 0.78f
            lienzo.drawText(ch.toString(), x, y, pincel)
        }
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        bitmap.recycle()
        return ids[0]
    }

    private companion object {
        const val COLUMNAS = 110
        const val LARGO = 16
        const val PASO = 8
        const val PASO_TIEMPO = 0.016f
        const val CARACTERES = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ@#\$%&*<>/|=+"
        const val COLUMNAS_ATLAS = 8
        const val FILAS_ATLAS = 7
        const val CELDA_ANCHO = 40
        const val CELDA_ALTO = 64
        val ESQUINAS = arrayOf(
            intArrayOf(0, 0), intArrayOf(1, 0), intArrayOf(1, 1),
            intArrayOf(0, 0), intArrayOf(1, 1), intArrayOf(0, 1),
        )

        const val VERTICES = """
            #version 300 es
            uniform mat4 uProyeccion;
            in vec3 aPosicion;
            in vec2 aUV;
            in vec3 aColor;
            out vec2 vUV;
            out vec3 vColor;
            void main() {
                gl_Position = uProyeccion * vec4(aPosicion, 1.0);
                vUV = aUV;
                vColor = aColor;
            }
        """

        const val FRAGMENTOS = """
            #version 300 es
            precision mediump float;
            uniform sampler2D uAtlas;
            uniform float uOpacidad;
            in vec2 vUV;
            in vec3 vColor;
            out vec4 salida;
            void main() {
                float tinta = texture(uAtlas, vUV).a;
                if (tinta < 0.05) discard;
                salida = vec4(vColor, tinta * uOpacidad);
            }
        """
    }
}
