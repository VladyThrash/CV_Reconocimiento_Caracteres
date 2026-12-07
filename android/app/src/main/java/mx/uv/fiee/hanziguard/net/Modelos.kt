package mx.uv.fiee.hanziguard.net

import mx.uv.fiee.hanziguard.camera.Rectangulo
import org.json.JSONObject

data class Candidato(val caracter: String, val confianza: Float)

/** Respuesta de `POST /reconocer`. */
data class Reconocimiento(
    val modeloCargado: Boolean,
    val hayTrazo: Boolean,
    /** Caja del carácter respecto a la región enviada. */
    val caja: Rectangulo?,
    val candidatos: List<Candidato>,
    /** PNG en base64 de la imagen preprocesada que recibe el modelo. */
    val vistaModelo: String?,
    val milisegundos: Float,
) {
    val principal: Candidato? get() = candidatos.firstOrNull()

    companion object {
        fun desdeJson(texto: String): Reconocimiento {
            val json = JSONObject(texto)
            val caja = json.optJSONObject("caja")?.let {
                Rectangulo(
                    it.getDouble("x").toFloat(), it.getDouble("y").toFloat(),
                    it.getDouble("w").toFloat(), it.getDouble("h").toFloat(),
                )
            }
            val lista = json.getJSONArray("candidatos")
            val candidatos = List(lista.length()) { i ->
                val c = lista.getJSONObject(i)
                Candidato(c.getString("caracter"), c.getDouble("confianza").toFloat())
            }
            return Reconocimiento(
                modeloCargado = json.getBoolean("modelo_cargado"),
                hayTrazo = json.getBoolean("hay_trazo"),
                caja = caja,
                candidatos = candidatos,
                vistaModelo = if (json.isNull("vista_modelo")) null else json.optString("vista_modelo"),
                milisegundos = json.optDouble("ms", 0.0).toFloat(),
            )
        }
    }
}

/** Respuesta de `GET /salud`. */
data class Salud(val modeloCargado: Boolean, val clases: Int, val detalle: String?) {
    companion object {
        fun desdeJson(texto: String): Salud {
            val json = JSONObject(texto)
            return Salud(
                modeloCargado = json.getBoolean("modelo_cargado"),
                clases = json.optInt("clases"),
                detalle = if (json.isNull("detalle")) null else json.optString("detalle"),
            )
        }
    }
}
