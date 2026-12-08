package mx.uv.fiee.hanziguard.gl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * El Archivo de la historia: caracteres que giran en hélice alrededor del centro. Cada uno es
 * un cuadro texturizado que siempre mira a la cámara; al corromperse enrojece, tiembla y cae.
 */
class ArchivoCaracteres {
    private val programa = ShaderProgram(SPRITE_VERTICES, SPRITE_FRAGMENTOS)
    private val atlas = crearAtlas()
    private val datos = FloatArray(TOTAL * 6 * PASO)
    private val buffer = bufferDeFlotantes(datos.size)
    private val centroMundo = FloatArray(4)
    private val centroVista = FloatArray(4)
    private val rostroVista = FloatArray(4)

    /**
     * @param visible fracción del Archivo que ya apareció (0 a 1).
     * @param corrupcion fracción dañada por el Intruso (0 a 1).
     * @param despejarRostro quita los caracteres que le taparían la cara al villano.
     */
    fun dibujar(
        proyeccion: FloatArray,
        vista: FloatArray,
        visible: Float,
        corrupcion: Float,
        tiempo: Float,
        despejarRostro: Boolean,
    ) {
        // Dónde queda el rostro visto desde la cámara
        Matrix.multiplyMV(rostroVista, 0, vista, 0, ROSTRO, 0)
        var n = 0
        for (i in 0 until TOTAL) {
            // Cada carácter aparece y se daña en un momento distinto, repartidos de forma uniforme
            val aparicion = ((visible * 1.2f - fraccion(i * 0.618f)) * 5f).coerceIn(0f, 1f)
            val dano = ((corrupcion * 1.2f - fraccion(i * 0.377f + 0.1f)) * 5f).coerceIn(0f, 1f)
            val escala = aparicion * (1f - 0.6f * dano)
            if (escala <= 0.01f) continue

            val angulo = i * ANGULO_AUREO + tiempo * 0.12f
            val radio = 1.1f + 0.5f * fraccion(i * 0.755f)
            val temblor = 0.04f * dano * sin(tiempo * 31f + i)
            centroMundo[0] = radio * sin(angulo) + temblor
            centroMundo[1] = -1.9f + 3.8f * i / (TOTAL - 1) - 0.5f * dano * dano
            centroMundo[2] = radio * cos(angulo)
            centroMundo[3] = 1f
            Matrix.multiplyMV(centroVista, 0, vista, 0, centroMundo, 0)
            if (-centroVista[2] < 0.8f) continue
            val delante = centroVista[2] > rostroVista[2]
            if (despejarRostro && delante &&
                abs(centroVista[0] - rostroVista[0]) < 0.8f && abs(centroVista[1] - rostroVista[1]) < 1f
            ) {
                continue
            }

            val brillo = 0.75f + 0.25f * sin(tiempo * 2f + i * 1.7f)
            val r = mezcla(0.45f * brillo, 1f, dano)
            val g = mezcla(0.95f * brillo, 0.1f, dano)
            val b = mezcla(brillo, 0.22f, dano)

            n = agregarCuadro(n, i % CARACTERES.length, MEDIO_LADO * escala, r, g, b)
        }
        pintar(proyeccion, n)
    }

    /** Un solo carácter suelto, en la posición del mundo que se indique. */
    fun dibujarSuelto(proyeccion: FloatArray, vista: FloatArray, caracter: Char, x: Float, y: Float, z: Float, medio: Float) {
        centroMundo[0] = x
        centroMundo[1] = y
        centroMundo[2] = z
        centroMundo[3] = 1f
        Matrix.multiplyMV(centroVista, 0, vista, 0, centroMundo, 0)
        pintar(proyeccion, agregarCuadro(0, CARACTERES.indexOf(caracter), medio, 1f, 0.85f, 0.35f))
    }

    /** Agrega a [datos], desde [inicio], los dos triángulos del carácter centrado en [centroVista]. */
    private fun agregarCuadro(inicio: Int, glifo: Int, medio: Float, r: Float, g: Float, b: Float): Int {
        val u0 = (glifo % COLUMNAS_ATLAS).toFloat() / COLUMNAS_ATLAS
        val v0 = (glifo / COLUMNAS_ATLAS).toFloat() / FILAS_ATLAS
        val u1 = u0 + 1f / COLUMNAS_ATLAS
        val v1 = v0 + 1f / FILAS_ATLAS
        var n = inicio
        for (esquina in ESQUINAS) {
            datos[n++] = centroVista[0] + if (esquina[0] == 0) -medio else medio
            datos[n++] = centroVista[1] + if (esquina[1] == 0) -medio else medio
            datos[n++] = centroVista[2]
            datos[n++] = if (esquina[0] == 0) u0 else u1
            datos[n++] = if (esquina[1] == 0) v1 else v0
            datos[n++] = r
            datos[n++] = g
            datos[n++] = b
        }
        return n
    }

    private fun pintar(proyeccion: FloatArray, n: Int) {
        if (n == 0) return
        buffer.position(0)
        buffer.put(datos, 0, n)

        programa.usar()
        GLES30.glUniformMatrix4fv(programa.uniforme("uProyeccion"), 1, false, proyeccion, 0)
        GLES30.glUniform1f(programa.uniforme("uOpacidad"), 1f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlas)
        GLES30.glUniform1i(programa.uniforme("uAtlas"), 0)

        // La cabeza tapa a los caracteres que quedan detrás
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

    private fun fraccion(x: Float) = x - x.toInt()

    private fun mezcla(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun crearAtlas(): Int {
        val bitmap = Bitmap.createBitmap(COLUMNAS_ATLAS * CELDA, FILAS_ATLAS * CELDA, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(bitmap)
        val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
            textSize = CELDA * 0.8f
            textAlign = Paint.Align.CENTER
        }
        val base = CELDA / 2f - (pincel.ascent() + pincel.descent()) / 2f
        CARACTERES.forEachIndexed { i, ch ->
            val x = (i % COLUMNAS_ATLAS) * CELDA + CELDA / 2f
            val y = (i / COLUMNAS_ATLAS) * CELDA + base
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
        const val CARACTERES = "人大中山水火口木日月天我你好女子学书字文爱国家马鸟鱼花雨风电车门手心目耳足言食土金石田妈"
        const val TOTAL = 66
        const val COLUMNAS_ATLAS = 8
        const val FILAS_ATLAS = 6
        const val CELDA = 96
        const val PASO = 8
        const val MEDIO_LADO = 0.13f
        const val ANGULO_AUREO = 2.39996f
        val ROSTRO = floatArrayOf(0f, -0.2f, 0f, 1f)
        val ESQUINAS = arrayOf(
            intArrayOf(0, 0), intArrayOf(1, 0), intArrayOf(1, 1),
            intArrayOf(0, 0), intArrayOf(1, 1), intArrayOf(0, 1),
        )
    }
}
