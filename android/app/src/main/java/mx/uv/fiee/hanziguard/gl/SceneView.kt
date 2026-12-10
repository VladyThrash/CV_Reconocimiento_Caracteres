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

    /** Segundos transcurridos del dibujo de trazos; cambia en cada cuadro sin rehacer la escena. */
    @Volatile
    var segundoDibujo = 0f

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
        private var archivo: ArchivoCaracteres? = null
        private var trazos: TrazosRenderer? = null
        private var decorado: Decorado? = null

        private var ancho = 1
        private var alto = 1
        private val proyeccion = FloatArray(16)
        private val proyeccionVillano = FloatArray(16)
        private val desplazamiento = FloatArray(16)
        private val vista = FloatArray(16)

        private var reloj = 0f
        private var anterior = 0L
        private var presencia = 0f
        private var golpe = 0f
        private var ultimoImpacto = 0

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            val camara = CameraBackground()
            fondo = camara
            villano = VillainRenderer(context)
            lluvia = CodeRain()
            archivo = ArchivoCaracteres()
            trazos = TrazosRenderer()
            decorado = Decorado()
            camara.alLlegarCuadro {}
            principal.post {
                surfaceTexture = camara.surfaceTexture
                oyenteCamara?.invoke(camara.surfaceTexture)
            }
            anterior = System.nanoTime()
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            ancho = width.coerceAtLeast(1)
            alto = height.coerceAtLeast(1)
            GLES30.glViewport(0, 0, ancho, alto)
        }

        override fun onDrawFrame(gl: GL10?) {
            val actual = escena
            val ahora = System.nanoTime()
            val dt = if (actual.congelada) 0f else ((ahora - anterior) / 1e9f).coerceIn(0f, 0.1f)
            reloj = (reloj + dt) % 600f
            val tiempo = reloj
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
            actual.dibujo?.let { trazos?.dibujar(it, segundoDibujo, tiempo, ancho, alto) }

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
            modelo.animador.cambiar(actual.expresion, actual.duracionGesto)
            modelo.avanzar(dt)
            modelo.hablar(actual.boca)
            if (actual.lluvia) lluvia?.avanzar(dt)
            if (actual.camaraCine == null && presencia <= 0f && !actual.lluvia) return

            // Lente del programa original: glFrustum con semialtura 0.5 en el plano cercano
            val aspecto = ancho.toFloat() / alto
            val cine = actual.camaraCine
            val lejos = if (cine == null) 7f else 40f
            Matrix.frustumM(proyeccion, 0, -APERTURA * aspecto, APERTURA * aspecto, -APERTURA, APERTURA, 1f, lejos)
            if (cine == null) {
                Matrix.setIdentityM(vista, 0)
                Matrix.translateM(vista, 0, 0f, 0f, -DISTANCIA)
            } else {
                val (x, y, z) = cine.posicion()
                val sx = 0.12f * actual.actores.temblor * sin(tiempo * 47f)
                val sy = 0.12f * actual.actores.temblor * sin(tiempo * 61f)
                Matrix.setLookAtM(vista, 0, x + sx, y + sy, z, sx, cine.alturaObjetivo + sy, cine.objetivoZ, 0f, 1f, 0f)
            }

            if (actual.lluvia) {
                val distancia = cine?.distancia ?: DISTANCIA
                lluvia?.dibujar(proyeccion, vista, distancia, actual.alerta, actual.opacidadLluvia)
            }

            // Con la cámara libre el villano queda en el centro del mundo, a tamaño fijo
            if (cine != null) {
                decorado?.dibujar(proyeccion, vista, actual, tiempo)
                if (presencia > 0f) {
                    val escala = ESCALA_CINE * (0.85f + 0.15f * presencia)
                    val vaiven = 4f * sin(tiempo * 0.9f)
                    modelo.dibujar(actual, proyeccion, vista, 0f, vaiven, escala, tiempo, presencia, golpe)
                }
                // Después del villano, para que su cabeza tape los caracteres de atrás
                if (actual.archivo > 0f) {
                    archivo?.dibujar(proyeccion, vista, actual.archivo, actual.corrupcion, tiempo, actual.villanoVisible)
                }
                dibujarRobo(actual.actores.robo)
                // El escudo va al final porque es transparente
                decorado?.dibujarEscudo(proyeccion, vista, actual, tiempo)
                return
            }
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

        /** El carácter 妈 sale del Archivo, se detiene frente al villano y termina en su boca. */
        private fun dibujarRobo(robo: Float) {
            if (robo <= 0f || robo >= 0.999f) return
            val salida = floatArrayOf(1.4f, 0.8f, 0.9f)
            val frente = floatArrayOf(0f, -0.1f, 1.5f)
            val dentro = floatArrayOf(0f, -0.55f, 0.5f)
            val (a, b) = if (robo < 0.6f) salida to frente else frente to dentro
            val t = if (robo < 0.6f) robo / 0.6f else (robo - 0.6f) / 0.4f
            val medio = if (robo < 0.6f) 0.24f else 0.24f * (1f - 0.8f * t)
            archivo?.dibujarSuelto(
                proyeccion, vista, '妈',
                a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, medio,
            )
        }
    }

    private companion object {
        const val APERTURA = 0.5f
        const val DISTANCIA = 3f
        const val ALTO_MODELO = 1.78f
        const val ANCHO_MODELO = 1.5f
        const val ESCALA_CINE = 1.2f
    }
}
