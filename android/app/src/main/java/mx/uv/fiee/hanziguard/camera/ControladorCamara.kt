package mx.uv.fiee.hanziguard.camera

import android.content.Context
import android.graphics.SurfaceTexture
import android.util.Size
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import mx.uv.fiee.hanziguard.gl.SceneView
import java.util.concurrent.Executors

/** Enlaza CameraX: la vista previa va a la textura OpenGL y los cuadros al analizador. */
class ControladorCamara(private val context: Context) {
    private val principal = ContextCompat.getMainExecutor(context)
    private val hiloAnalisis = Executors.newSingleThreadExecutor()
    private var proveedor: ProcessCameraProvider? = null
    private var camara: Camera? = null
    private var vista: SceneView? = null
    private var activo = false

    fun iniciar(
        dueno: LifecycleOwner,
        vista: SceneView,
        analizador: ImageAnalysis.Analyzer,
        alIniciar: (tieneLinterna: Boolean) -> Unit,
        alFallar: (String) -> Unit,
    ) {
        activo = true
        this.vista = vista
        val futuro = ProcessCameraProvider.getInstance(context)
        futuro.addListener({
            if (!activo) return@addListener
            try {
                val disponible = futuro.get()
                proveedor = disponible

                // Misma relación 4:3 en ambos casos para que compartan el campo de visión
                val resolucion = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    )
                    .build()
                val vistaPrevia = Preview.Builder().setResolutionSelector(resolucion).build()
                val analisis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolucion)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analisis.setAnalyzer(hiloAnalisis, analizador)

                val selector = if (disponible.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }
                disponible.unbindAll()
                val enlazada = disponible.bindToLifecycle(dueno, selector, vistaPrevia, analisis)
                camara = enlazada
                vista.alDisponerDeCamara { textura ->
                    vistaPrevia.setSurfaceProvider(principal) { solicitud -> atender(solicitud, textura, vista) }
                }
                alIniciar(enlazada.cameraInfo.hasFlashUnit())
            } catch (e: Exception) {
                alFallar("No se pudo abrir la cámara: ${e.message}")
            }
        }, principal)
    }

    private fun atender(solicitud: SurfaceRequest, textura: SurfaceTexture, vista: SceneView) {
        val resolucion = solicitud.resolution
        textura.setDefaultBufferSize(resolucion.width, resolucion.height)
        solicitud.setTransformationInfoListener(principal) { info ->
            val girada = info.rotationDegrees % 180 != 0
            vista.tamanoImagen =
                if (girada) resolucion.height to resolucion.width else resolucion.width to resolucion.height
        }
        val superficie = Surface(textura)
        solicitud.provideSurface(superficie, principal) { superficie.release() }
    }

    fun linterna(encendida: Boolean) {
        camara?.cameraControl?.enableTorch(encendida)
    }

    fun detener() {
        activo = false
        vista?.alDisponerDeCamara(null)
        proveedor?.unbindAll()
        camara = null
    }

    fun liberar() {
        detener()
        hiloAnalisis.shutdown()
    }
}
