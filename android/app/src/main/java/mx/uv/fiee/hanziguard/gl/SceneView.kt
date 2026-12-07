package mx.uv.fiee.hanziguard.gl

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import mx.uv.fiee.hanziguard.camera.Recorte
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.min
import kotlin.math.sin

/** Única superficie OpenGL de la app: video de la cámara, lluvia de código y villano. */
class SceneView(context: Context) : GLSurfaceView(context) {
    private val principal = Handler(Looper.getMainLooper())
    private val renderizador = Renderizador()

    @Volatile
    var escena = Escena()

    /** Tamaño de la imagen de la cámara ya orientada, para recortarla sin deformarla. */
    @Volatile
    var tamanoImagen: Pair<Int, Int> = 0 to 0

    private var surfaceTexture: SurfaceTexture? = null
    private var oyenteCamara: ((SurfaceTexture) -> Unit)? = null

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        preserveEGLContextOnPause = true
        setRenderer(renderizador)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    /** Se llama en el hilo principal cada vez que hay una textura disponible para la cámara. */
    fun alDisponerDeCamara(oyente: ((SurfaceTexture) -> Unit)?) {
        oyenteCamara = oyente
        surfaceTexture?.let { oyente?.invoke(it) }
    }

    private inner class Renderizador : Renderer {
        private var fondo: CameraBackground? = null
        private var villano: VillainRenderer? = null
        private var lluvia: CodeRain? = null

        private var ancho = 1
        private var alto = 1
        private val proyeccion = FloatArray(16)
        private val proyeccionVillano = FloatArray(16)
        private val desplazamiento = FloatArray(16)
        private val vista = FloatArray(16)

        private var inicio = 0L
        private var anterior = 0L
        private var presencia = 0f
        private var golpe = 0f
        private var ultimoImpacto = 0

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            val camara = CameraBackground()
            fondo = camara
            villano = VillainRenderer(context)
            lluvia = CodeRain()
            camara.alLlegarCuadro {}
            principal.post {
                surfaceTexture = camara.surfaceTexture
                oyenteCamara?.invoke(camara.surfaceTexture)
            }
            inicio = System.nanoTime()
            anterior = inicio
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            ancho = width.coerceAtLeast(1)
            alto = height.coerceAtLeast(1)
            GLES30.glViewport(0, 0, ancho, alto)
        }

        override fun onDrawFrame(gl: GL10?) {
            val actual = escena
            val ahora = System.nanoTime()
            val dt = ((ahora - anterior) / 1e9f).coerceIn(0f, 0.1f)
            val tiempo = ((ahora - inicio) / 1e9f) % 600f
            anterior = ahora

            GLES30.glDepthMask(true)
            GLES30.glColorMask(true, true, true, true)
            if (actual.alerta) GLES30.glClearColor(0.09f, 0.0f, 0.03f, 1f)
            else GLES30.glClearColor(0.02f, 0.045f, 0.07f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

            fondo?.let { camara ->
                camara.actualizar()
                if (actual.camaraVisible) {
                    val (w, h) = tamanoImagen
                    camara.dibujar(Recorte.centrado(w, h, ancho, alto), tiempo, actual.glitch, actual.alerta)
                } else {
                    camara.descartar()
                }
            }
            GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)

            // Materialización y desvanecimiento del villano
            val objetivo = if (actual.villanoVisible) 1f else 0f
            val paso = dt / 0.6f
            presencia = if (presencia < objetivo) min(objetivo, presencia + paso) else maxOf(objetivo, presencia - paso)
            if (actual.impacto != ultimoImpacto) {
                ultimoImpacto = actual.impacto
                golpe = 1f
            }
            golpe = maxOf(0f, golpe - dt / 0.5f)

            val modelo = villano ?: return
            modelo.animador.cambiar(actual.expresion)
            modelo.avanzar(dt)
            if (actual.lluvia) lluvia?.avanzar(dt)
            if (presencia <= 0f && !actual.lluvia) return

            // Lente del programa original: glFrustum con semialtura 0.5 en el plano cercano
            val aspecto = ancho.toFloat() / alto
            Matrix.frustumM(proyeccion, 0, -APERTURA * aspecto, APERTURA * aspecto, -APERTURA, APERTURA, 1f, 7f)
            Matrix.setIdentityM(vista, 0)
            Matrix.translateM(vista, 0, 0f, 0f, -DISTANCIA)

            if (actual.lluvia) lluvia?.dibujar(proyeccion, vista, DISTANCIA, actual.alerta, 0.85f)
            if (presencia <= 0f) return

            // Se desplaza la imagen proyectada para ubicar al villano sin cambiar su perspectiva
            Matrix.setIdentityM(desplazamiento, 0)
            Matrix.translateM(desplazamiento, 0, 0f, actual.centroY, 0f)
            Matrix.multiplyMM(proyeccionVillano, 0, desplazamiento, 0, proyeccion, 0)

            val alturaVisible = 2f * APERTURA * DISTANCIA
            val porAlto = actual.altura * alturaVisible / ALTO_MODELO
            val porAncho = 0.92f * alturaVisible * aspecto / ANCHO_MODELO
            val escala = min(porAlto, porAncho) * (0.85f + 0.15f * presencia)

            val giroY = actual.giroY + if (actual.balanceo) 24f * sin(tiempo * 0.9f) else 0f
            val giroX = actual.giroX + if (actual.balanceo) 5f * sin(tiempo * 1.3f) else 0f

            modelo.dibujar(actual, proyeccionVillano, vista, giroX, giroY, escala, tiempo, presencia, golpe)
        }
    }

    private companion object {
        const val APERTURA = 0.5f
        const val DISTANCIA = 3f
        const val ALTO_MODELO = 1.78f
        const val ANCHO_MODELO = 1.5f
    }
}
