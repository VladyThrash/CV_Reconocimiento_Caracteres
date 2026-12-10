package mx.uv.fiee.hanziguard.net

import mx.uv.fiee.hanziguard.camera.Rectangulo
import mx.uv.fiee.hanziguard.trazos.Punto
import mx.uv.fiee.hanziguard.trazos.normalizar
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

/** Radical, componente o pariente de un carácter. */
data class Parte(val caracter: String, val pinyin: List<String>, val significado: String?)

/** Respuesta de `GET /caracter/{c}`: lo que la base de datos sabe del carácter. */
data class Ficha(
    val caracter: String,
    val pinyin: List<String>,
    val significado: String?,
    /** "es" o "en" (cuando todavía no hay traducción); null sin significado. */
    val idioma: String?,
    /** true si la traducción es automática y nadie la ha revisado. */
    val sinRevisar: Boolean,
    val radical: Parte?,
    val componentes: List<Parte>,
    /** Otros caracteres con el mismo radical. */
    val familia: List<Parte> = emptyList(),
) {
    companion object {
        fun desdeJson(texto: String): Ficha {
            val json = JSONObject(texto)
            val componentes = json.getJSONArray("componentes")
            val familia = json.optJSONArray("familia")
            return Ficha(
                caracter = json.getString("caracter"),
                pinyin = lecturas(json),
                significado = textoOpcional(json, "significado"),
                idioma = textoOpcional(json, "idioma"),
                sinRevisar = json.optBoolean("sin_revisar"),
                radical = json.optJSONObject("radical")?.let(::parte),
                componentes = List(componentes.length()) { parte(componentes.getJSONObject(it)) },
                familia = List(familia?.length() ?: 0) { parte(familia!!.getJSONObject(it)) },
            )
        }

        private fun parte(json: JSONObject) =
            Parte(json.getString("caracter"), lecturas(json), textoOpcional(json, "significado"))

        private fun lecturas(json: JSONObject): List<String> {
            val lista = json.getJSONArray("pinyin")
            return List(lista.length()) { lista.getString(it) }
        }

        private fun textoOpcional(json: JSONObject, clave: String): String? =
            if (json.isNull(clave)) null else json.getString(clave)
    }
}

/** Respuesta de `GET /trazos/{c}`: contorno SVG y recorrido de cada trazo, en orden de escritura. */
data class Trazos(val caracter: String, val contornos: List<String>, val medianas: List<List<Punto>>) {
    companion object {
        fun desdeJson(texto: String): Trazos {
            val json = JSONObject(texto)
            val contornos = json.getJSONArray("contornos")
            val medianas = json.getJSONArray("medianas")
            return Trazos(
                caracter = json.getString("caracter"),
                contornos = List(contornos.length()) { contornos.getString(it) },
                medianas = List(medianas.length()) { i ->
                    val puntos = medianas.getJSONArray(i)
                    List(puntos.length()) {
                        val p = puntos.getJSONArray(it)
                        normalizar(p.getDouble(0).toFloat(), p.getDouble(1).toFloat())
                    }
                },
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
