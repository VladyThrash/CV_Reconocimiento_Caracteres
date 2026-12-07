package mx.uv.fiee.hanziguard.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Toma la región enfocada por la retícula, la comprime en JPEG y la entrega para enviarla
 * al servidor. [enviar] es bloqueante: mientras hay una petición en curso, CameraX descarta
 * los cuadros intermedios y solo conserva el más reciente.
 */
class AnalizadorCuadros(
    private val region: () -> SolicitudRegion?,
    private val enviar: (ByteArray) -> Unit,
) : ImageAnalysis.Analyzer {

    /** Retícula en coordenadas normalizadas de la vista, junto con el tamaño de esa vista. */
    data class SolicitudRegion(val reticula: Rectangulo, val anchoVista: Int, val altoVista: Int)

    private var ultimoEnvio = 0L

    override fun analyze(image: ImageProxy) {
        val jpeg = image.use { cuadro ->
            val ahora = SystemClock.elapsedRealtime()
            if (ahora - ultimoEnvio < INTERVALO_MINIMO_MS) return
            val solicitud = region() ?: return
            ultimoEnvio = ahora
            recortar(cuadro, solicitud)
        }
        enviar(jpeg)
    }

    private fun recortar(cuadro: ImageProxy, solicitud: SolicitudRegion): ByteArray {
        val original = cuadro.toBitmap()
        val giro = Matrix().apply { postRotate(cuadro.imageInfo.rotationDegrees.toFloat()) }
        val derecha = Bitmap.createBitmap(original, 0, 0, original.width, original.height, giro, true)

        val recorte = Recorte.centrado(derecha.width, derecha.height, solicitud.anchoVista, solicitud.altoVista)
        val px = RegionPixeles.de(recorte.vistaAImagen(solicitud.reticula), derecha.width, derecha.height)
        var region = Bitmap.createBitmap(derecha, px.x, px.y, px.ancho, px.alto)

        val mayor = max(region.width, region.height)
        if (mayor > LADO_MAXIMO) {
            val factor = LADO_MAXIMO.toFloat() / mayor
            region = Bitmap.createScaledBitmap(
                region, (region.width * factor).toInt(), (region.height * factor).toInt(), true,
            )
        }
        return ByteArrayOutputStream().use { salida ->
            region.compress(Bitmap.CompressFormat.JPEG, 90, salida)
            salida.toByteArray()
        }
    }

    private companion object {
        const val INTERVALO_MINIMO_MS = 350L
        const val LADO_MAXIMO = 800
    }
}
