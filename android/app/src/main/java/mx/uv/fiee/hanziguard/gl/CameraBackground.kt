package mx.uv.fiee.hanziguard.gl

import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES30
import mx.uv.fiee.hanziguard.camera.Recorte

/** Video de la cámara como textura de fondo, con interferencia cromática durante las intrusiones. */
class CameraBackground {
    private val programa = ShaderProgram(VERTICES, FRAGMENTOS)
    private val idTextura: Int
    val surfaceTexture: SurfaceTexture

    private val transformacion = FloatArray(16)
    private val cuadro = bufferDeFlotantes(16).apply {
        // x, y, u, v
        put(floatArrayOf(-1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f, 1f, 1f, 1f, 1f))
    }

    @Volatile
    private var cuadroNuevo = false
    var tieneImagen = false
        private set

    init {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        idTextura = ids[0]
        val destino = GLES11Ext.GL_TEXTURE_EXTERNAL_OES
        GLES30.glBindTexture(destino, idTextura)
        GLES30.glTexParameteri(destino, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(destino, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(destino, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(destino, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        surfaceTexture = SurfaceTexture(idTextura)
    }

    fun alLlegarCuadro(avisar: () -> Unit) {
        surfaceTexture.setOnFrameAvailableListener {
            cuadroNuevo = true
            avisar()
        }
    }

    /** Olvida la imagen anterior (al salir del escáner). */
    fun descartar() {
        tieneImagen = false
    }

    /** Debe llamarse en cada cuadro para no dejar bloqueada la cola de la cámara. */
    fun actualizar() {
        if (cuadroNuevo) {
            cuadroNuevo = false
            surfaceTexture.updateTexImage()
            surfaceTexture.getTransformMatrix(transformacion)
            tieneImagen = true
        }
    }

    fun dibujar(recorte: Recorte, tiempo: Float, glitch: Float, alerta: Boolean) {
        if (!tieneImagen) return
        programa.usar()
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, idTextura)
        GLES30.glUniform1i(programa.uniforme("uCamara"), 0)
        GLES30.glUniformMatrix4fv(programa.uniforme("uTransformacion"), 1, false, transformacion, 0)
        GLES30.glUniform2f(programa.uniforme("uRecorte"), recorte.escalaX, recorte.escalaY)
        GLES30.glUniform1f(programa.uniforme("uTiempo"), tiempo)
        GLES30.glUniform1f(programa.uniforme("uGlitch"), glitch)
        GLES30.glUniform1f(programa.uniforme("uAlerta"), if (alerta) 1f else 0f)
        val posicion = programa.atributo("aPosicion")
        val uv = programa.atributo("aUV")
        cuadro.enlazarAtributo(posicion, 2, 0, 4)
        cuadro.enlazarAtributo(uv, 2, 2, 4)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(posicion)
        GLES30.glDisableVertexAttribArray(uv)
    }

    private companion object {
        // GLSL ES 1.00: es la versión que todos los dispositivos aceptan con texturas externas
        const val VERTICES = """
            attribute vec2 aPosicion;
            attribute vec2 aUV;
            uniform vec2 uRecorte;
            varying vec2 vPantalla;
            varying vec2 vUV;
            void main() {
                gl_Position = vec4(aPosicion, 0.0, 1.0);
                vPantalla = aUV;
                vUV = (aUV - 0.5) * uRecorte + 0.5;
            }
        """

        const val FRAGMENTOS = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES uCamara;
            uniform mat4 uTransformacion;
            uniform float uTiempo;
            uniform float uGlitch;
            uniform float uAlerta;
            varying vec2 vPantalla;
            varying vec2 vUV;

            float azar(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }

            vec3 muestra(vec2 uv) {
                return texture2D(uCamara, (uTransformacion * vec4(uv, 0.0, 1.0)).xy).rgb;
            }

            void main() {
                vec2 uv = vUV;
                float instante = floor(uTiempo * 10.0);
                float franja = floor(vPantalla.y * 26.0);
                float activa = step(0.86, azar(vec2(franja, instante)));
                uv.x += (azar(vec2(instante, franja)) - 0.5) * 0.12 * uGlitch * activa;

                float separacion = 0.012 * uGlitch;
                vec3 color = vec3(muestra(uv + vec2(separacion, 0.0)).r, muestra(uv).g,
                                  muestra(uv - vec2(separacion, 0.0)).b);

                // Alerta: se oscurece el video para que el holograma resalte (el análisis usa
                // los cuadros originales), con viñeta carmesí, líneas de escaneo y estática
                color *= mix(vec3(1.0), vec3(0.50, 0.40, 0.44), uAlerta);
                vec2 centro = vPantalla - 0.5;
                float vineta = smoothstep(0.18, 0.70, length(centro));
                color = mix(color, vec3(0.75, 0.0, 0.14), vineta * 0.7 * uAlerta);
                float linea = step(0.5, fract(vPantalla.y * 180.0 - uTiempo * 4.0));
                color *= 1.0 - 0.16 * linea * uAlerta;
                float estatica = azar(floor(vPantalla * 260.0) + instante);
                color += (estatica - 0.5) * 0.35 * uGlitch * vineta;
                gl_FragColor = vec4(color, 1.0);
            }
        """
    }
}
