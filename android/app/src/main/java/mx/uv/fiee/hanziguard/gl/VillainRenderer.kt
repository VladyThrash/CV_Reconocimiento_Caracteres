package mx.uv.fiee.hanziguard.gl

import android.content.Context
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.FloatBuffer

/**
 * Dibuja el villano con OpenGL ES 3.0. Reemplaza el pipeline fijo del programa original:
 * la iluminación Blinn-Phong de GL_LIGHT0 (con dos caras y GL_MODULATE) se calcula en el
 * shader, y se agregan los modos holograma, alámbrico e interferencia.
 */
class VillainRenderer(context: Context) {
    private val malla = context.assets.open("enemigo/malla.txt").bufferedReader().use(MallaRostro::leer)
    val animador = AnimadorRostro(malla)
    private val geometria = GeometriaVillano(malla)

    private val programa = ShaderProgram(VERTICES, FRAGMENTOS)
    private val textura = cargarTextura(context, "enemigo/textura_anonymous.bmp")

    private class Pieza(
        val origen: BufferVertices,
        val color: FloatArray,
        val especular: Float,
        val brillo: Float,
        val conTextura: Boolean,
    ) {
        val buffer: FloatBuffer = bufferDeFlotantes(origen.datos.size)
    }

    // Materiales del programa original
    private val cara = Pieza(geometria.cara, floatArrayOf(1f, 1f, 1f), 0.45f, 45f, true)
    private val nuca = Pieza(geometria.nuca, floatArrayOf(1f, 1f, 1f), 0.45f, 45f, true)
    private val capucha = Pieza(geometria.capucha, floatArrayOf(0.14f, 0.14f, 0.16f), 0.08f, 10f, false)
    private val borde = Pieza(geometria.bordeCapucha, floatArrayOf(0.34f, 0.34f, 0.37f), 0.08f, 10f, false)

    private val mvp = FloatArray(16)
    private val modeloVista = FloatArray(16)
    private val modelo = FloatArray(16)
    private val luzVista = FloatArray(4)
    private val luz2Vista = FloatArray(4)

    private val poseHablando = FloatArray(animador.posiciones.size)
    private var boca = 0f

    init {
        subirGeometria()
    }

    fun avanzar(segundos: Float) {
        if (animador.avanzar(segundos)) subirGeometria()
    }

    /** Abre la boca encima del gesto actual; se llama después de [avanzar] en cada cuadro. */
    fun hablar(apertura: Float) {
        if (apertura == 0f && boca == 0f) return
        boca = apertura
        animador.conBoca(apertura, poseHablando)
        subirGeometria(poseHablando)
    }

    private fun subirGeometria(pose: FloatArray = animador.posiciones) {
        geometria.reconstruir(pose)
        for (p in listOf(cara, nuca, capucha, borde)) {
            p.buffer.position(0)
            p.buffer.put(p.origen.datos, 0, p.origen.vertices * BufferVertices.PASO)
        }
    }

    /**
     * @param presencia 0 invisible, 1 totalmente materializado.
     * @param golpe 1 justo al recibir daño, decae hasta 0.
     */
    fun dibujar(
        escena: Escena,
        proyeccion: FloatArray,
        vista: FloatArray,
        giroX: Float,
        giroY: Float,
        escala: Float,
        tiempo: Float,
        presencia: Float,
        golpe: Float,
    ) {
        Matrix.setIdentityM(modelo, 0)
        Matrix.rotateM(modelo, 0, giroX, 1f, 0f, 0f)
        Matrix.rotateM(modelo, 0, giroY, 0f, 1f, 0f)
        Matrix.scaleM(modelo, 0, escala, escala, escala)
        // Centra la pieza respecto a la altura del rostro para que gire sobre sí misma
        Matrix.translateM(modelo, 0, 0f, 0f, 0.25f)
        Matrix.multiplyMM(modeloVista, 0, vista, 0, modelo, 0)
        Matrix.multiplyMM(mvp, 0, proyeccion, 0, modeloVista, 0)
        // La luz queda fija en el mundo, como al colocarla después de la matriz de vista
        Matrix.multiplyMV(luzVista, 0, vista, 0, LUZ_MUNDO, 0)
        Matrix.multiplyMV(luz2Vista, 0, vista, 0, LUZ_INTRUSA, 0)

        val estilo = escena.estilo
        programa.usar()
        GLES30.glUniformMatrix4fv(programa.uniforme("uMVP"), 1, false, mvp, 0)
        GLES30.glUniformMatrix4fv(programa.uniforme("uModeloVista"), 1, false, modeloVista, 0)
        GLES30.glUniform3f(programa.uniforme("uLuz"), luzVista[0], luzVista[1], luzVista[2])
        GLES30.glUniform3f(programa.uniforme("uLuz2"), luz2Vista[0], luz2Vista[1], luz2Vista[2])
        GLES30.glUniform1f(programa.uniforme("uIntensidad2"), escena.luzIntrusa)
        GLES30.glUniform1f(programa.uniforme("uTiempo"), tiempo)
        GLES30.glUniform1f(programa.uniforme("uGlitch"), maxOf(escena.glitch, 1f - presencia, golpe))
        GLES30.glUniform1f(programa.uniforme("uPresencia"), presencia)
        GLES30.glUniform1f(programa.uniforme("uGolpe"), golpe)
        GLES30.glUniform1i(programa.uniforme("uEstilo"), estilo.ordinal)
        val tinte = if (escena.alerta) floatArrayOf(1f, 0.09f, 0.27f) else floatArrayOf(0f, 0.9f, 1f)
        GLES30.glUniform3fv(programa.uniforme("uTinte"), 1, tinte, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textura)
        GLES30.glUniform1i(programa.uniforme("uTextura"), 0)

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
        val piezas = if (escena.capucha) listOf(cara, nuca, capucha, borde) else listOf(cara, nuca)

        if (estilo == EstiloVillano.HOLOGRAMA || presencia < 1f) {
            // Pasada de profundidad: evita que se transparenten las caras interiores
            GLES30.glColorMask(false, false, false, false)
            GLES30.glDepthFunc(GLES30.GL_LESS)
            piezas.forEach { dibujarPieza(it, escena.textura) }
            GLES30.glColorMask(true, true, true, true)
        }
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        piezas.forEach { dibujarPieza(it, escena.textura) }
    }

    private fun dibujarPieza(p: Pieza, usarTextura: Boolean) {
        GLES30.glUniform1i(programa.uniforme("uUsarTextura"), if (p.conTextura && usarTextura) 1 else 0)
        // Sin textura la cara usa el color "piel" del original
        val color = if (p.conTextura && !usarTextura) PIEL else p.color
        GLES30.glUniform3fv(programa.uniforme("uColor"), 1, color, 0)
        GLES30.glUniform1f(programa.uniforme("uEspecular"), p.especular)
        GLES30.glUniform1f(programa.uniforme("uBrillo"), p.brillo)

        val paso = BufferVertices.PASO
        val posicion = programa.atributo("aPosicion")
        val normal = programa.atributo("aNormal")
        val uv = programa.atributo("aUV")
        val bari = programa.atributo("aBaricentrica")
        p.buffer.enlazarAtributo(posicion, 3, 0, paso)
        p.buffer.enlazarAtributo(normal, 3, 3, paso)
        p.buffer.enlazarAtributo(uv, 2, 6, paso)
        p.buffer.enlazarAtributo(bari, 3, 8, paso)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, p.origen.vertices)
        for (a in intArrayOf(posicion, normal, uv, bari)) if (a >= 0) GLES30.glDisableVertexAttribArray(a)
    }

    private fun cargarTextura(context: Context, ruta: String): Int {
        val bitmap = context.assets.open(ruta).use { BitmapFactory.decodeStream(it) }
            ?: error("No se pudo decodificar la textura $ruta")
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        bitmap.recycle()
        return ids[0]
    }

    private companion object {
        val LUZ_MUNDO = floatArrayOf(2f, 4f, 5f, 1f)

        /** Segunda luz, baja y lateral, para el tono amenazante de la cinemática. */
        val LUZ_INTRUSA = floatArrayOf(-3f, -2f, 1.5f, 1f)
        val PIEL = floatArrayOf(0.85f, 0.70f, 0.72f)

        const val VERTICES = """
            #version 300 es
            uniform mat4 uMVP;
            uniform mat4 uModeloVista;
            uniform float uTiempo;
            uniform float uGlitch;
            in vec3 aPosicion;
            in vec3 aNormal;
            in vec2 aUV;
            in vec3 aBaricentrica;
            out vec3 vPosicion;
            out vec3 vNormal;
            out vec2 vUV;
            out vec3 vBaricentrica;

            float azar(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }

            void main() {
                vec4 recorte = uMVP * vec4(aPosicion, 1.0);
                // Interferencia: franjas horizontales que se desplazan a saltos
                float franja = floor(aPosicion.y * 14.0);
                float instante = floor(uTiempo * 12.0);
                float activa = step(0.78, azar(vec2(franja, instante)));
                recorte.x += (azar(vec2(instante, franja)) - 0.5) * 0.45 * uGlitch * activa * recorte.w;
                gl_Position = recorte;
                vPosicion = vec3(uModeloVista * vec4(aPosicion, 1.0));
                vNormal = mat3(uModeloVista) * aNormal;
                // La textura BMP tiene el origen abajo; Android la carga desde arriba
                vUV = vec2(aUV.x, 1.0 - aUV.y);
                vBaricentrica = aBaricentrica;
            }
        """

        const val FRAGMENTOS = """
            #version 300 es
            precision highp float;
            uniform sampler2D uTextura;
            uniform int uUsarTextura;
            uniform int uEstilo;        // 0 sólido, 1 holograma, 2 alámbrico
            uniform vec3 uColor;
            uniform vec3 uTinte;
            uniform vec3 uLuz;
            uniform vec3 uLuz2;
            uniform float uIntensidad2;
            uniform float uEspecular;
            uniform float uBrillo;
            uniform float uTiempo;
            uniform float uGlitch;
            uniform float uPresencia;
            uniform float uGolpe;
            in vec3 vPosicion;
            in vec3 vNormal;
            in vec2 vUV;
            in vec3 vBaricentrica;
            out vec4 salida;

            void main() {
                vec3 n = normalize(vNormal);
                if (!gl_FrontFacing) n = -n;
                vec3 l = normalize(uLuz - vPosicion);
                vec3 h = normalize(l + vec3(0.0, 0.0, 1.0));
                float difusa = max(dot(n, l), 0.0);
                float espec = difusa > 0.0 ? pow(max(dot(n, h), 0.0), uBrillo) : 0.0;
                // 0.55 = ambiente global de OpenGL (0.2) + ambiente de la luz (0.35)
                vec3 color = clamp(uColor * (0.55 + difusa) + vec3(uEspecular * espec), 0.0, 1.0);
                if (uUsarTextura == 1) color *= texture(uTextura, vUV).rgb;
                float difusa2 = max(dot(n, normalize(uLuz2 - vPosicion)), 0.0);
                color = clamp(color + uTinte * difusa2 * uIntensidad2 * 0.55, 0.0, 1.0);

                float alfa = 1.0;
                if (uEstilo == 1) {
                    float contorno = pow(1.0 - abs(dot(n, normalize(-vPosicion))), 2.0);
                    float linea = 0.72 + 0.28 * step(0.5, fract(gl_FragCoord.y / 6.0 - uTiempo * 3.0));
                    float luma = dot(color, vec3(0.299, 0.587, 0.114));
                    color = mix(color, uTinte * (0.25 + luma), 0.55) + uTinte * contorno * 0.8;
                    alfa = clamp((0.86 + contorno * 0.14) * linea, 0.0, 1.0);
                    alfa *= 0.93 + 0.07 * sin(uTiempo * 37.0);
                } else if (uEstilo == 2) {
                    vec3 ancho = fwidth(vBaricentrica) * 1.4;
                    vec3 trazo = smoothstep(vec3(0.0), ancho, vBaricentrica);
                    float arista = 1.0 - min(min(trazo.x, trazo.y), trazo.z);
                    color = mix(uTinte * 0.08, uTinte, arista);
                    alfa = mix(0.18, 1.0, arista);
                }

                // Separación de color durante la interferencia y destello al recibir daño
                float barra = step(0.93, fract(vPosicion.y * 3.0 + uTiempo * 2.3));
                color = mix(color, uTinte, barra * uGlitch * 0.8);
                color = mix(color, vec3(1.0), uGolpe * 0.65);
                salida = vec4(color, alfa * uPresencia);
            }
        """
    }
}
