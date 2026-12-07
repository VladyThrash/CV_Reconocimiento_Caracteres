package mx.uv.fiee.hanziguard.camera

/** Rectángulo en coordenadas normalizadas (0 a 1), con el origen arriba a la izquierda. */
data class Rectangulo(val x: Float, val y: Float, val ancho: Float, val alto: Float)

/**
 * Recorte centrado ("center crop") de una imagen para llenar una vista: fracción visible
 * de la imagen en cada eje. La vista previa y el análisis usan la misma relación de aspecto,
 * así que este cálculo relaciona lo que se ve en pantalla con los pixeles analizados.
 */
data class Recorte(val escalaX: Float, val escalaY: Float) {

    /** Convierte un rectángulo de la pantalla al rectángulo correspondiente de la imagen. */
    fun vistaAImagen(r: Rectangulo) = Rectangulo(
        x = 0.5f + (r.x - 0.5f) * escalaX,
        y = 0.5f + (r.y - 0.5f) * escalaY,
        ancho = r.ancho * escalaX,
        alto = r.alto * escalaY,
    )

    companion object {
        val NINGUNO = Recorte(1f, 1f)

        fun centrado(anchoImagen: Int, altoImagen: Int, anchoVista: Int, altoVista: Int): Recorte {
            if (anchoImagen <= 0 || altoImagen <= 0 || anchoVista <= 0 || altoVista <= 0) return NINGUNO
            val imagen = anchoImagen.toFloat() / altoImagen
            val vista = anchoVista.toFloat() / altoVista
            return if (imagen > vista) Recorte(vista / imagen, 1f) else Recorte(1f, imagen / vista)
        }
    }
}

/** Región en pixeles que se recorta de la imagen analizada. */
data class RegionPixeles(val x: Int, val y: Int, val ancho: Int, val alto: Int) {
    companion object {
        fun de(r: Rectangulo, anchoImagen: Int, altoImagen: Int): RegionPixeles {
            val x = (r.x * anchoImagen).toInt().coerceIn(0, anchoImagen - 1)
            val y = (r.y * altoImagen).toInt().coerceIn(0, altoImagen - 1)
            val ancho = Math.round(r.ancho * anchoImagen).coerceIn(1, anchoImagen - x)
            val alto = Math.round(r.alto * altoImagen).coerceIn(1, altoImagen - y)
            return RegionPixeles(x, y, ancho, alto)
        }
    }
}
