package mx.uv.fiee.hanziguard.net

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Cliente HTTP del servidor de inferencia. Las llamadas son bloqueantes. */
class ClienteReconocimiento {
    private val http = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    @Throws(IOException::class)
    fun salud(servidor: String): Salud {
        val peticion = Request.Builder().url(ruta(servidor, "salud")).build()
        return Salud.desdeJson(ejecutar(peticion))
    }

    @Throws(IOException::class)
    fun reconocer(servidor: String, jpeg: ByteArray, modo: String, charset: String): Reconocimiento {
        val url = ruta(servidor, "reconocer").newBuilder()
            .addQueryParameter("modo", modo)
            .addQueryParameter("charset", charset)
            .addQueryParameter("top_k", "5")
            .build()
        val peticion = Request.Builder().url(url).post(jpeg.toRequestBody("image/jpeg".toMediaType())).build()
        return Reconocimiento.desdeJson(ejecutar(peticion))
    }

    /** Devuelve null si el diccionario no tiene ese carácter. */
    @Throws(IOException::class)
    fun ficha(servidor: String, caracter: String): Ficha? =
        consultarBase(servidor, "caracter", caracter)?.let(Ficha::desdeJson)

    /** Devuelve null si no hay orden de trazos para ese carácter. */
    @Throws(IOException::class)
    fun trazos(servidor: String, caracter: String): Trazos? =
        consultarBase(servidor, "trazos", caracter)?.let(Trazos::desdeJson)

    private fun consultarBase(servidor: String, recurso: String, caracter: String): String? {
        val url = ruta(servidor, recurso).newBuilder().addPathSegment(caracter).build()
        http.newCall(Request.Builder().url(url).build()).execute().use { respuesta ->
            if (respuesta.code == 404) return null
            if (respuesta.code == 503) throw IOException("La base de datos no está disponible")
            if (!respuesta.isSuccessful) throw IOException("El servidor respondió ${respuesta.code}")
            return respuesta.body.string()
        }
    }

    private fun ejecutar(peticion: Request): String =
        http.newCall(peticion).execute().use { respuesta ->
            if (!respuesta.isSuccessful) throw IOException("El servidor respondió ${respuesta.code}")
            respuesta.body.string()
        }

    private fun ruta(servidor: String, recurso: String): HttpUrl =
        normalizar(servidor)?.toHttpUrlOrNull()?.newBuilder()?.addPathSegment(recurso)?.build()
            ?: throw IOException("Dirección de servidor no válida")

    companion object {
        /** Acepta "192.168.1.5:8000" o una URL completa. Devuelve null si no es válida. */
        fun normalizar(entrada: String): String? {
            val limpia = entrada.trim().trimEnd('/')
            if (limpia.isEmpty()) return null
            val conEsquema = if ("://" in limpia) limpia else "http://$limpia"
            return conEsquema.takeIf { it.toHttpUrlOrNull() != null }
        }
    }
}
