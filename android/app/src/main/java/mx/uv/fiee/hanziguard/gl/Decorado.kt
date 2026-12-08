package mx.uv.fiee.hanziguard.gl

import android.opengl.GLES30
import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Escenario y héroe de la cinemática. Todo está hecho con un mismo cubo que se mueve y se
 * estira; el héroe es una jerarquía armada con una pila de matrices (como glPushMatrix).
 */
class Decorado {
    private val programa = ShaderProgram(VERTICES, FRAGMENTOS)
    private val cubo = crearCubo()

    private val pila = ArrayDeque<FloatArray>()
    private var actual = FloatArray(16)
    private val parte = FloatArray(16)
    private val vistaProyeccion = FloatArray(16)
    private val mvp = FloatArray(16)

    /** Lo opaco: piso, torres, héroe, ojos y proyectil. */
    fun dibujar(proyeccion: FloatArray, vista: FloatArray, escena: Escena, tiempo: Float) {
        preparar(proyeccion, vista, escena)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDepthMask(true)

        piso()
        torres(escena.alerta)
        val actores = escena.actores
        if (actores.heroe) heroe(actores, tiempo)
        if (actores.ojos > 0f) ojos(actores.ojos)
        if (actores.ataque > 0f && actores.ataque < 0.999f) {
            val z = 0.6f + (actores.heroeZ - 0.6f - DISTANCIA_ESCUDO) * actores.ataque
            empujar()
            Matrix.translateM(actual, 0, 0f, -0.9f, z)
            Matrix.rotateM(actual, 0, tiempo * 400f, 1f, 1f, 0f)
            bloque(0f, 0f, 0f, 0.35f, 0.35f, 0.35f, ROJO, emisivo = true)
            sacar()
        }
        terminar()
    }

    /** Lámina transparente delante del héroe. */
    fun dibujarEscudo(proyeccion: FloatArray, vista: FloatArray, escena: Escena, tiempo: Float) {
        val actores = escena.actores
        if (actores.escudo <= 0f) return
        preparar(proyeccion, vista, escena)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        val lado = 1.5f * actores.escudo
        val pulso = 0.3f + 0.08f * sin(tiempo * 8f)
        bloque(0f, -0.9f, actores.heroeZ - DISTANCIA_ESCUDO, lado, lado, 0.04f, CIAN, emisivo = true, alfa = pulso)
        GLES30.glDepthMask(true)
        terminar()
    }

    /** Dos ojos inclinados; no les afecta la penumbra que oscurece todo lo demás. */
    private fun ojos(intensidad: Float) {
        GLES30.glUniform1f(programa.uniforme("uPenumbra"), 1f)
        for (lado in intArrayOf(-1, 1)) {
            empujar()
            Matrix.translateM(actual, 0, 0.3f * lado, -0.05f, 0.6f)
            Matrix.rotateM(actual, 0, 18f * lado, 0f, 0f, 1f)
            bloque(0f, 0f, 0f, 0.3f * intensidad, 0.09f * intensidad, 0.05f, ROJO, emisivo = true)
            sacar()
        }
    }

    private fun piso() {
        for (fila in -8 until 8) {
            for (columna in -8 until 8) {
                val color = if ((fila + columna) % 2 == 0) PISO_CLARO else PISO_OSCURO
                bloque(columna * 1.5f + 0.75f, SUELO - 0.1f, fila * 1.5f + 0.75f, 1.5f, 0.2f, 1.5f, color)
            }
        }
    }

    /** Anillo de torres con ventanas; queda abierto al frente, por donde entra el héroe. */
    private fun torres(alerta: Boolean) {
        val luz = if (alerta) ROJO else CIAN
        for (i in 0 until 14) {
            val angulo = i * 360f / 14
            if (angulo < 40f || angulo > 320f) continue
            val alto = 4f + (i * 7 % 5)
            empujar()
            Matrix.rotateM(actual, 0, angulo, 0f, 1f, 0f)
            Matrix.translateM(actual, 0, 0f, SUELO, 12.5f)
            bloque(0f, alto / 2f, 0f, 1.6f, alto, 1f, TORRE)
            for (ventana in 1..3) {
                bloque(0f, alto * ventana / 4f, -0.51f, 0.9f, 0.12f, 0.02f, luz, emisivo = true)
            }
            sacar()
        }
    }

    /** Mira hacia -z (hacia el villano). Cada empujar/sacar es una articulación. */
    private fun heroe(actores: Actores, tiempo: Float) {
        val paso = sin(tiempo * 6f) * actores.caminar
        empujar()
        Matrix.translateM(actual, 0, 0f, SUELO + 0.05f * abs(paso), actores.heroeZ)

        // Piernas: giran desde la cadera, una al contrario de la otra
        for (lado in intArrayOf(-1, 1)) {
            empujar()
            Matrix.translateM(actual, 0, 0.15f * lado, 0.7f, 0f)
            Matrix.rotateM(actual, 0, 30f * paso * lado, 1f, 0f, 0f)
            bloque(0f, -0.35f, 0f, 0.2f, 0.7f, 0.22f, PANTALON)
            sacar()
        }

        // Torso y cabeza con visor
        bloque(0f, 1.03f, 0f, 0.55f, 0.66f, 0.3f, TRAJE)
        bloque(0f, 1.1f, 0.16f, 0.12f, 0.3f, 0.02f, CIAN, emisivo = true)
        bloque(0f, 1.55f, 0f, 0.34f, 0.34f, 0.34f, PIEL)
        bloque(0f, 1.73f, 0.02f, 0.38f, 0.1f, 0.38f, PANTALON)
        bloque(0f, 1.57f, -0.18f, 0.36f, 0.09f, 0.03f, CIAN, emisivo = true)

        // Brazos: giran desde el hombro; el derecho además se levanta
        for (lado in intArrayOf(-1, 1)) {
            empujar()
            Matrix.translateM(actual, 0, 0.36f * lado, 1.3f, 0f)
            val levantado = if (lado == 1) 90f * actores.brazo else 0f
            Matrix.rotateM(actual, 0, levantado - 25f * paso * lado, 1f, 0f, 0f)
            bloque(0f, -0.28f, 0f, 0.15f, 0.62f, 0.17f, TRAJE)
            bloque(0f, -0.64f, 0f, 0.13f, 0.12f, 0.15f, PIEL)
            sacar()
        }
        sacar()
    }

    private fun empujar() {
        pila.addLast(actual.copyOf())
    }

    private fun sacar() {
        actual = pila.removeLast()
    }

    private fun preparar(proyeccion: FloatArray, vista: FloatArray, escena: Escena) {
        Matrix.multiplyMM(vistaProyeccion, 0, proyeccion, 0, vista, 0)
        Matrix.setIdentityM(actual, 0)
        pila.clear()
        programa.usar()
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        // Segunda luz: roja en alerta, cian en calma, colocada donde está el villano
        val tinte = if (escena.alerta) ROJO else CIAN
        GLES30.glUniform3fv(programa.uniforme("uTinte"), 1, tinte, 0)
        GLES30.glUniform1f(programa.uniforme("uIntensidad"), 0.15f + 0.5f * escena.luzIntrusa)
        GLES30.glUniform1f(programa.uniforme("uPenumbra"), 1f - 0.85f * escena.actores.ojos)
        val posicion = programa.atributo("aPosicion")
        val normal = programa.atributo("aNormal")
        cubo.enlazarAtributo(posicion, 3, 0, 6)
        cubo.enlazarAtributo(normal, 3, 3, 6)
    }

    private fun terminar() {
        GLES30.glDisableVertexAttribArray(programa.atributo("aPosicion"))
        GLES30.glDisableVertexAttribArray(programa.atributo("aNormal"))
    }

    /** Un cubo en (x, y, z), con tamaño (ancho, alto, fondo), dentro de la matriz actual. */
    private fun bloque(
        x: Float, y: Float, z: Float,
        ancho: Float, alto: Float, fondo: Float,
        color: FloatArray,
        emisivo: Boolean = false,
        alfa: Float = 1f,
    ) {
        actual.copyInto(parte)
        Matrix.translateM(parte, 0, x, y, z)
        Matrix.scaleM(parte, 0, ancho, alto, fondo)
        Matrix.multiplyMM(mvp, 0, vistaProyeccion, 0, parte, 0)
        GLES30.glUniformMatrix4fv(programa.uniforme("uMVP"), 1, false, mvp, 0)
        GLES30.glUniformMatrix4fv(programa.uniforme("uModelo"), 1, false, parte, 0)
        GLES30.glUniform4f(programa.uniforme("uColor"), color[0], color[1], color[2], alfa)
        GLES30.glUniform1i(programa.uniforme("uEmisivo"), if (emisivo) 1 else 0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 36)
    }

    /** Cubo de lado 1 centrado en el origen: 6 caras, 2 triángulos cada una, con su normal. */
    private fun crearCubo(): java.nio.FloatBuffer {
        val datos = FloatArray(36 * 6)
        var n = 0
        val esquinas = arrayOf(-1 to -1, 1 to -1, 1 to 1, -1 to -1, 1 to 1, -1 to 1)
        for (eje in 0 until 3) {
            for (signo in intArrayOf(-1, 1)) {
                val normal = FloatArray(3).also { it[eje] = signo.toFloat() }
                for ((u, v) in esquinas) {
                    val p = FloatArray(3)
                    p[eje] = 0.5f * signo
                    p[(eje + 1) % 3] = 0.5f * u
                    p[(eje + 2) % 3] = 0.5f * v
                    for (c in p) datos[n++] = c
                    for (c in normal) datos[n++] = c
                }
            }
        }
        return bufferDeFlotantes(datos.size).apply { put(datos) }
    }

    private companion object {
        const val SUELO = -2f
        const val DISTANCIA_ESCUDO = 0.6f

        val CIAN = floatArrayOf(0f, 0.9f, 1f)
        val ROJO = floatArrayOf(1f, 0.09f, 0.27f)
        val PISO_CLARO = floatArrayOf(0.13f, 0.2f, 0.27f)
        val PISO_OSCURO = floatArrayOf(0.06f, 0.1f, 0.15f)
        val TORRE = floatArrayOf(0.16f, 0.22f, 0.32f)
        val TRAJE = floatArrayOf(0.2f, 0.45f, 0.75f)
        val PANTALON = floatArrayOf(0.16f, 0.18f, 0.25f)
        val PIEL = floatArrayOf(0.92f, 0.72f, 0.58f)

        const val VERTICES = """
            #version 300 es
            uniform mat4 uMVP;
            uniform mat4 uModelo;
            in vec3 aPosicion;
            in vec3 aNormal;
            out vec3 vNormal;
            out vec3 vMundo;
            void main() {
                gl_Position = uMVP * vec4(aPosicion, 1.0);
                vNormal = mat3(uModelo) * aNormal;
                vMundo = vec3(uModelo * vec4(aPosicion, 1.0));
            }
        """

        const val FRAGMENTOS = """
            #version 300 es
            precision mediump float;
            uniform vec4 uColor;
            uniform vec3 uTinte;
            uniform float uIntensidad;
            uniform float uPenumbra;
            uniform int uEmisivo;
            in vec3 vNormal;
            in vec3 vMundo;
            out vec4 salida;
            void main() {
                vec3 color = uColor.rgb;
                if (uEmisivo == 0) {
                    vec3 n = normalize(vNormal);
                    float principal = max(dot(n, normalize(vec3(0.4, 1.0, 0.6))), 0.0);
                    float segunda = max(dot(n, normalize(vec3(0.0, 0.5, 0.0) - vMundo)), 0.0);
                    color = color * (0.45 + 0.75 * principal) + uTinte * segunda * uIntensidad * 0.5;
                }
                salida = vec4(color * uPenumbra, uColor.a);
            }
        """
    }
}
