package mx.uv.fiee.hanziguard.gl

import android.opengl.GLES30
import android.opengl.Matrix
import mx.uv.fiee.hanziguard.trazos.GeometriaCaracter
import mx.uv.fiee.hanziguard.trazos.PASO
import java.nio.FloatBuffer
import kotlin.math.sin

/** Carácter que se está dibujando y dónde: [centroY] normalizado (-1 a 1) y [lado] respecto al alto. */
data class DibujoEscena(val geometria: GeometriaCaracter, val centroY: Float, val lado: Float)

/**
 * Modelo 3D de un carácter que se escribe trazo a trazo: los pendientes se ven como guía tenue,
 * el actual en ámbar crece siguiendo su recorrido y los terminados quedan en cian.
 */
class TrazosRenderer {
    private val programa = ShaderProgram(VERTICES, FRAGMENTOS)
    private val fondo = ShaderProgram(VERTICES_FONDO, FRAGMENTOS_FONDO)
    private val cuadro = bufferDeFlotantes(12)

    private var cargada: GeometriaCaracter? = null
    private var buffers: List<FloatBuffer> = emptyList()

    private val proyeccion = FloatArray(16)
    private val desplazamiento = FloatArray(16)
    private val camara = FloatArray(16)
    private val vista = FloatArray(16)
    private val modelo = FloatArray(16)

    fun dibujar(dibujo: DibujoEscena, segundo: Float, tiempo: Float, ancho: Int, alto: Int) {
        cargar(dibujo.geometria)
        val aspecto = ancho.toFloat() / alto
        val momento = dibujo.geometria.linea.en(segundo)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        dibujarFondo(dibujo, aspecto)

        Matrix.frustumM(camara, 0, -APERTURA * aspecto, APERTURA * aspecto, -APERTURA, APERTURA, 1f, 7f)
        Matrix.setIdentityM(desplazamiento, 0)
        Matrix.translateM(desplazamiento, 0, 0f, dibujo.centroY, 0f)
        Matrix.multiplyMM(proyeccion, 0, desplazamiento, 0, camara, 0)
        Matrix.setIdentityM(vista, 0)
        Matrix.translateM(vista, 0, 0f, 0f, -DISTANCIA)

        // Vaivén suave para que se note el volumen sin perder la forma del carácter
        val escala = dibujo.lado * 2f * APERTURA * DISTANCIA * 0.9f
        Matrix.setIdentityM(modelo, 0)
        Matrix.rotateM(modelo, 0, -16f, 1f, 0f, 0f)
        Matrix.rotateM(modelo, 0, 28f * sin(tiempo * 0.8f), 0f, 1f, 0f)
        Matrix.scaleM(modelo, 0, escala, escala, escala)

        programa.usar()
        GLES30.glUniformMatrix4fv(programa.uniforme("uProyeccion"), 1, false, proyeccion, 0)
        GLES30.glUniformMatrix4fv(programa.uniforme("uVista"), 1, false, vista, 0)
        GLES30.glUniformMatrix4fv(programa.uniforme("uModelo"), 1, false, modelo, 0)
        val posicion = programa.atributo("aPosicion")
        val normal = programa.atributo("aNormal")
        val avance = programa.atributo("aAvance")

        fun trazo(i: Int, vertices: Int, revelado: Float, color: FloatArray, plano: Boolean) {
            val buffer = buffers[i]
            buffer.enlazarAtributo(posicion, 3, 0, PASO)
            buffer.enlazarAtributo(normal, 3, 3, PASO)
            buffer.enlazarAtributo(avance, 1, 6, PASO)
            GLES30.glUniform1f(programa.uniforme("uRevelado"), revelado)
            GLES30.glUniform4fv(programa.uniforme("uColor"), 1, color, 0)
            GLES30.glUniform1f(programa.uniforme("uPlano"), if (plano) 1f else 0f)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertices)
        }

        val trazos = dibujo.geometria.trazos
        if (!momento.terminado) {
            for (i in trazos.indices) trazo(i, trazos[i].verticesFrente, 2f, GUIA, true)
        }

        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(true)
        for (i in 0..momento.trazo) {
            val actual = i == momento.trazo && !momento.terminado && momento.avance < 1f
            if (actual && momento.avance <= 0f) continue
            trazo(
                i, trazos[i].total,
                revelado = if (actual) momento.avance else 2f,
                color = if (momento.terminado) COMPLETO else if (i == momento.trazo) ACTUAL else HECHO,
                plano = false,
            )
        }
        for (a in intArrayOf(posicion, normal, avance)) if (a >= 0) GLES30.glDisableVertexAttribArray(a)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    /** Panel oscuro que separa el modelo del video de la cámara. */
    private fun dibujarFondo(dibujo: DibujoEscena, aspecto: Float) {
        val medioY = dibujo.lado * 1.02f
        val medioX = medioY / aspecto
        val y = dibujo.centroY
        cuadro.position(0)
        cuadro.put(
            floatArrayOf(
                -medioX, y - medioY, medioX, y - medioY, medioX, y + medioY,
                -medioX, y - medioY, medioX, y + medioY, -medioX, y + medioY,
            ),
        )
        fondo.usar()
        val posicion = fondo.atributo("aPosicion")
        cuadro.enlazarAtributo(posicion, 2, 0, 2)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glDisableVertexAttribArray(posicion)
    }

    private fun cargar(geometria: GeometriaCaracter) {
        if (geometria === cargada) return
        cargada = geometria
        buffers = geometria.trazos.map { trazo ->
            bufferDeFlotantes(trazo.vertices.size).also {
                it.put(trazo.vertices)
                it.position(0)
            }
        }
    }

    private companion object {
        const val APERTURA = 0.5f
        const val DISTANCIA = 3f
        val GUIA = floatArrayOf(0.55f, 0.75f, 0.8f, 0.16f)
        val HECHO = floatArrayOf(0.35f, 0.9f, 1f, 1f)
        val ACTUAL = floatArrayOf(1f, 0.72f, 0.15f, 1f)
        val COMPLETO = floatArrayOf(0.35f, 1f, 0.65f, 1f)

        const val VERTICES = """
            #version 300 es
            uniform mat4 uProyeccion;
            uniform mat4 uVista;
            uniform mat4 uModelo;
            in vec3 aPosicion;
            in vec3 aNormal;
            in float aAvance;
            out vec3 vNormal;
            out float vAvance;
            void main() {
                vNormal = mat3(uModelo) * aNormal;
                vAvance = aAvance;
                gl_Position = uProyeccion * uVista * uModelo * vec4(aPosicion, 1.0);
            }
        """

        const val FRAGMENTOS = """
            #version 300 es
            precision mediump float;
            uniform vec4 uColor;
            uniform float uRevelado;
            uniform float uPlano;
            in vec3 vNormal;
            in float vAvance;
            out vec4 salida;
            void main() {
                if (vAvance > uRevelado) discard;
                vec3 luz = normalize(vec3(0.45, 0.6, 0.75));
                float difusa = max(dot(normalize(vNormal), luz), 0.0);
                float brillo = mix(0.3 + 0.75 * difusa, 1.0, uPlano);
                salida = vec4(uColor.rgb * brillo, uColor.a);
            }
        """

        const val VERTICES_FONDO = """
            #version 300 es
            in vec2 aPosicion;
            void main() {
                gl_Position = vec4(aPosicion, 0.0, 1.0);
            }
        """

        const val FRAGMENTOS_FONDO = """
            #version 300 es
            precision mediump float;
            out vec4 salida;
            void main() {
                salida = vec4(0.02, 0.05, 0.08, 0.95);
            }
        """
    }
}
