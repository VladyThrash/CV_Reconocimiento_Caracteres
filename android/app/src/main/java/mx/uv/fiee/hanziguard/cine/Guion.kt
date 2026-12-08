package mx.uv.fiee.hanziguard.cine

import mx.uv.fiee.hanziguard.gl.Actores
import mx.uv.fiee.hanziguard.gl.CamaraCine
import mx.uv.fiee.hanziguard.gl.Expresion

/** Estado de la imagen en un instante del acto; entre dos fotogramas clave se interpola. */
data class Fotograma(
    /** Segundos desde que empieza el acto. */
    val segundo: Float,
    val camara: CamaraCine,
    val villano: Boolean = false,
    val expresion: Expresion = Expresion.NEUTRO,
    val glitch: Float = 0f,
    /** Cuánto del Archivo de caracteres está a la vista (0 a 1). */
    val archivo: Float = 0f,
    /** Cuánto del Archivo ha dañado el Intruso (0 a 1). */
    val corrupcion: Float = 0f,
    val luzIntrusa: Float = 0f,
    val lluvia: Float = 0f,
    val alerta: Boolean = false,
    val actores: Actores = Actores(),
)

enum class Voz(val etiqueta: String) { VISOR("VISOR"), NARRADOR(""), INTRUSO("EL INTRUSO"), TITULO("") }

data class Subtitulo(val desde: Float, val hasta: Float, val voz: Voz, val texto: String)

data class Acto(
    val titulo: String,
    val duracion: Float,
    val fotogramas: List<Fotograma>,
    val subtitulos: List<Subtitulo>,
)

/** Órbita, elevación, distancia, altura a la que mira y cuánto se adelanta ese punto. */
private fun camara(orbita: Float, elevacion: Float, distancia: Float, altura: Float, z: Float = 0f) =
    CamaraCine(orbita, elevacion, distancia, altura, z)

private val HEROE = Actores(heroe = true)

/*
 * La historia en cinco actos. Cada toma tiene un fotograma al empezar y otro al terminar.
 * Para cortar de una toma a otra, la anterior termina una centésima antes (11.99 y 12).
 */
val GUION: List<Acto> = listOf(
    Acto(
        titulo = "El Archivo",
        duracion = 24f,
        fotogramas = listOf(
            // Grúa: baja sobre el Archivo
            Fotograma(0f, camara(0f, 28f, 11f, -0.3f), archivo = 0.2f, lluvia = 0.4f),
            Fotograma(11.99f, camara(35f, 8f, 8f, -0.3f), archivo = 1f, lluvia = 0.35f),
            // El héroe entra caminando, visto de espaldas
            Fotograma(
                12f, camara(0f, 14f, 4.8f, -0.8f, 6.2f), archivo = 1f, lluvia = 0.35f,
                actores = Actores(heroe = true, heroeZ = 6.2f, caminar = 1f),
            ),
            Fotograma(
                20f, camara(0f, 10f, 4.5f, -0.8f, 3.4f), archivo = 1f, lluvia = 0.35f,
                actores = Actores(heroe = true, caminar = 1f),
            ),
            Fotograma(21f, camara(0f, 9f, 4.4f, -0.75f, 3.4f), archivo = 1f, lluvia = 0.35f, actores = HEROE),
            Fotograma(24f, camara(0f, 8f, 4.2f, -0.7f, 3.4f), archivo = 1f, lluvia = 0.35f, actores = HEROE),
        ),
        subtitulos = listOf(
            Subtitulo(1f, 6.5f, Voz.NARRADOR, "Hace más de tres mil años que se escribe con estos signos."),
            Subtitulo(7f, 11.8f, Voz.NARRADOR, "En esta bóveda se guarda lo que significa cada uno."),
            Subtitulo(13f, 17f, Voz.VISOR, "Identidad confirmada: Analista."),
            Subtitulo(18f, 23.5f, Voz.NARRADOR, "Mientras alguien pueda leerlos, la red resiste."),
        ),
    ),
    Acto(
        titulo = "La intrusión",
        duracion = 24f,
        fotogramas = listOf(
            // Primer plano del héroe
            Fotograma(0f, camara(150f, 4f, 3.2f, -0.7f, 3.4f), archivo = 1f, lluvia = 0.35f, actores = HEROE),
            Fotograma(6.99f, camara(205f, 2f, 2.8f, -0.65f, 3.4f), archivo = 1f, lluvia = 0.35f, actores = HEROE),
            // Suena la alarma
            Fotograma(
                7f, camara(-25f, 12f, 8.5f, -0.5f), glitch = 0.8f, archivo = 1f, corrupcion = 0.15f,
                lluvia = 0.7f, alerta = true, actores = HEROE,
            ),
            Fotograma(
                12.99f, camara(-8f, 8f, 7.5f, -0.5f), glitch = 0.3f, archivo = 1f, corrupcion = 0.35f,
                lluvia = 0.7f, alerta = true, actores = HEROE,
            ),
            // A oscuras solo se ven dos ojos
            Fotograma(13f, camara(0f, 0f, 4.6f, -0.1f), lluvia = 0.15f, alerta = true),
            Fotograma(14.5f, camara(0f, 0f, 4.4f, -0.1f), lluvia = 0.15f, alerta = true, actores = Actores(ojos = 1f)),
            Fotograma(18.99f, camara(0f, 0f, 3.6f, -0.1f), lluvia = 0.15f, alerta = true, actores = Actores(ojos = 1f)),
            // Aparece el villano
            Fotograma(
                19f, camara(0f, -4f, 4.6f, -0.2f), villano = true, glitch = 1f, luzIntrusa = 0.4f,
                lluvia = 0.8f, alerta = true,
            ),
            Fotograma(
                21f, camara(0f, -5f, 4.2f, -0.2f), villano = true, expresion = Expresion.MALICIA, glitch = 0.15f,
                luzIntrusa = 0.6f, lluvia = 0.8f, alerta = true,
            ),
            Fotograma(
                24f, camara(0f, -6f, 3.5f, -0.2f), villano = true, expresion = Expresion.MALICIA, glitch = 0.1f,
                luzIntrusa = 0.7f, lluvia = 0.8f, alerta = true,
            ),
        ),
        subtitulos = listOf(
            Subtitulo(0.3f, 2.8f, Voz.NARRADOR, "Y ese alguien eres tú."),
            Subtitulo(3f, 6.8f, Voz.TITULO, "HANZIGUARD"),
            Subtitulo(7.3f, 11.5f, Voz.VISOR, "¡Alerta! Acceso no autorizado."),
            Subtitulo(15f, 18.8f, Voz.INTRUSO, "Vaya… un guardián."),
            Subtitulo(20.5f, 23.8f, Voz.INTRUSO, "Qué tierno."),
        ),
    ),
    Acto(
        titulo = "El robo",
        duracion = 24f,
        fotogramas = listOf(
            // Contrapicado: se ve más grande
            Fotograma(
                0f, camara(-20f, -16f, 5f, -0.2f), villano = true, expresion = Expresion.MALICIA, archivo = 0.8f,
                corrupcion = 0.3f, luzIntrusa = 0.8f, lluvia = 0.8f, alerta = true,
            ),
            Fotograma(
                7.99f, camara(12f, -10f, 4.4f, -0.2f), villano = true, expresion = Expresion.FELIZ, archivo = 0.8f,
                corrupcion = 0.4f, luzIntrusa = 0.8f, lluvia = 0.8f, alerta = true,
            ),
            // Se lleva el carácter 妈
            Fotograma(
                8f, camara(-55f, 4f, 5.6f, -0.2f, 0.8f), villano = true, expresion = Expresion.FELIZ, archivo = 0.8f,
                corrupcion = 0.4f, luzIntrusa = 0.8f, lluvia = 0.7f, alerta = true,
                actores = Actores(robo = 0.01f),
            ),
            Fotograma(
                12f, camara(-45f, 3f, 5.2f, -0.2f, 0.8f), villano = true, expresion = Expresion.FELIZ, archivo = 0.6f,
                corrupcion = 0.45f, luzIntrusa = 0.8f, lluvia = 0.7f, alerta = true,
                actores = Actores(robo = 0.6f),
            ),
            Fotograma(
                15.99f, camara(-35f, 2f, 4.8f, -0.2f, 0.8f), villano = true, expresion = Expresion.FELIZ, archivo = 0.6f,
                corrupcion = 0.5f, luzIntrusa = 0.8f, lluvia = 0.7f, alerta = true,
                actores = Actores(robo = 0.62f),
            ),
            // Primer plano del rostro
            Fotograma(
                16f, camara(0f, 0f, 4.4f, -0.2f), villano = true, expresion = Expresion.TRISTE, archivo = 0.5f,
                corrupcion = 0.5f, luzIntrusa = 0.9f, lluvia = 0.8f, alerta = true,
                actores = Actores(robo = 0.62f),
            ),
            Fotograma(
                18f, camara(2f, -1f, 4.1f, -0.22f), villano = true, expresion = Expresion.TRISTE, archivo = 0.5f,
                corrupcion = 0.55f, luzIntrusa = 0.9f, lluvia = 0.8f, alerta = true,
                actores = Actores(robo = 1f),
            ),
            Fotograma(
                20f, camara(4f, -2f, 3.8f, -0.22f), villano = true, expresion = Expresion.ENOJADO, glitch = 0.15f,
                archivo = 0.5f, corrupcion = 0.6f, luzIntrusa = 1f, lluvia = 0.8f, alerta = true,
            ),
            Fotograma(
                24f, camara(6f, -3f, 3.5f, -0.22f), villano = true, expresion = Expresion.ENOJADO, glitch = 0.2f,
                archivo = 0.5f, corrupcion = 0.65f, luzIntrusa = 1f, lluvia = 0.8f, alerta = true,
            ),
        ),
        subtitulos = listOf(
            Subtitulo(0.5f, 3.4f, Voz.TITULO, "EL INTRUSO"),
            Subtitulo(3.6f, 7.9f, Voz.INTRUSO, "Tanto cuidado por unos garabatos que casi nadie quiere aprender."),
            Subtitulo(9f, 12.5f, Voz.INTRUSO, "Mira este. Mamá."),
            Subtitulo(13f, 15.8f, Voz.INTRUSO, "Me lo llevo."),
            Subtitulo(17f, 23.5f, Voz.INTRUSO, "Un día leerás ese nombre… y solo verás manchas."),
        ),
    ),
    Acto(
        titulo = "El cortafuegos",
        duracion = 20f,
        fotogramas = listOf(
            // Plano general: el Archivo se corrompe
            Fotograma(
                0f, camara(25f, 14f, 9f, -0.4f), villano = true, expresion = Expresion.ENOJADO, archivo = 1f,
                corrupcion = 0.5f, luzIntrusa = 0.9f, lluvia = 0.8f, alerta = true, actores = HEROE,
            ),
            Fotograma(
                2f, camara(12f, 12f, 8.7f, -0.4f), villano = true, expresion = Expresion.LOCURA, glitch = 0.5f,
                archivo = 1f, corrupcion = 0.6f, luzIntrusa = 1f, lluvia = 0.9f, alerta = true, actores = HEROE,
            ),
            Fotograma(
                5.99f, camara(-15f, 8f, 8.2f, -0.4f), villano = true, expresion = Expresion.LOCURA, glitch = 0.5f,
                archivo = 1f, corrupcion = 0.9f, luzIntrusa = 1f, lluvia = 0.9f, alerta = true, actores = HEROE,
            ),
            // De lado: levanta el brazo, sale el escudo y llega el ataque
            Fotograma(
                6f, camara(60f, 10f, 10.3f, -0.7f, 1.7f), villano = true, expresion = Expresion.ENOJADO,
                archivo = 0.4f, corrupcion = 0.9f, luzIntrusa = 0.8f, lluvia = 0.5f, alerta = true, actores = HEROE,
            ),
            Fotograma(
                7.5f, camara(63f, 10f, 10.2f, -0.7f, 1.7f), villano = true, expresion = Expresion.ENOJADO,
                archivo = 0.4f, corrupcion = 0.9f, luzIntrusa = 0.8f, lluvia = 0.5f, alerta = true,
                actores = Actores(heroe = true, brazo = 1f),
            ),
            Fotograma(
                8.5f, camara(65f, 10f, 10.1f, -0.7f, 1.7f), villano = true, expresion = Expresion.LOCURA,
                archivo = 0.4f, corrupcion = 0.9f, luzIntrusa = 0.8f, lluvia = 0.5f, alerta = true,
                actores = Actores(heroe = true, brazo = 1f, escudo = 1f),
            ),
            Fotograma(
                9f, camara(66f, 10f, 10f, -0.7f, 1.7f), villano = true, expresion = Expresion.LOCURA,
                archivo = 0.4f, corrupcion = 0.9f, luzIntrusa = 1f, lluvia = 0.5f, alerta = true,
                actores = Actores(heroe = true, brazo = 1f, escudo = 1f),
            ),
            Fotograma(
                10.19f, camara(68f, 9f, 9.8f, -0.7f, 1.7f), villano = true, expresion = Expresion.LOCURA,
                archivo = 0.4f, corrupcion = 0.9f, luzIntrusa = 1f, lluvia = 0.5f, alerta = true,
                actores = Actores(heroe = true, brazo = 1f, escudo = 1f, ataque = 1f),
            ),
            // Impacto
            Fotograma(
                10.2f, camara(68f, 9f, 9.8f, -0.7f, 1.7f), villano = true, glitch = 0.9f,
                archivo = 0.4f, corrupcion = 0.7f, luzIntrusa = 1f, lluvia = 0.5f, alerta = true,
                actores = Actores(heroe = true, brazo = 1f, escudo = 1f, ataque = 1f, temblor = 1f),
            ),
            Fotograma(
                12.99f, camara(72f, 8f, 9.5f, -0.7f, 1.7f), villano = true, glitch = 0.2f,
                archivo = 0.4f, corrupcion = 0.5f, luzIntrusa = 0.8f, lluvia = 0.5f, alerta = true,
                actores = Actores(heroe = true, brazo = 1f, escudo = 1f),
            ),
            // Por encima del hombro: el villano huye
            Fotograma(
                13f, camara(7f, 13f, 6.8f, -0.5f), villano = true, expresion = Expresion.MALICIA, glitch = 0.3f,
                archivo = 0.6f, corrupcion = 0.5f, luzIntrusa = 0.8f, lluvia = 0.6f, alerta = true,
                actores = Actores(heroe = true, brazo = 1f, escudo = 0.6f),
            ),
            Fotograma(
                18.5f, camara(5f, 11f, 6.5f, -0.4f), villano = true, expresion = Expresion.MALICIA, glitch = 1f,
                archivo = 0.8f, corrupcion = 0.4f, luzIntrusa = 0.8f, lluvia = 0.6f, alerta = true,
                actores = Actores(heroe = true, brazo = 1f, escudo = 0.6f),
            ),
            Fotograma(
                19f, camara(5f, 11f, 6.5f, -0.4f), glitch = 1f, archivo = 0.8f, corrupcion = 0.4f,
                lluvia = 0.5f, alerta = true, actores = HEROE,
            ),
        ),
        subtitulos = listOf(
            Subtitulo(0.3f, 5.8f, Voz.INTRUSO, "Sin lectura no hay cortafuegos. Y entonces, todo es mío."),
            Subtitulo(6.8f, 9.6f, Voz.VISOR, "¡Cortafuegos arriba!"),
            Subtitulo(10.5f, 12.8f, Voz.INTRUSO, "¿Así que sabes pelear?"),
            Subtitulo(13.2f, 16f, Voz.INTRUSO, "Entraré cuando menos lo esperes."),
            Subtitulo(16.3f, 19.8f, Voz.INTRUSO, "Recupéralo… si sabes reconocerlo."),
        ),
    ),
    Acto(
        titulo = "Tu misión",
        duracion = 18f,
        fotogramas = listOf(
            // El Archivo se recompone
            Fotograma(0f, camara(0f, 10f, 8f, -0.5f, 1.7f), archivo = 0.5f, corrupcion = 0.7f, lluvia = 0.4f, actores = HEROE),
            Fotograma(6f, camara(20f, 9f, 7.8f, -0.5f, 1.7f), archivo = 1f, lluvia = 0.4f, actores = HEROE),
            Fotograma(11.99f, camara(38f, 8f, 7.6f, -0.5f, 1.7f), archivo = 1f, lluvia = 0.35f, actores = HEROE),
            // La cámara entra al Archivo: de ahí se pasa al escáner
            Fotograma(12f, camara(0f, 4f, 6f, -0.2f), archivo = 1f, lluvia = 0.35f),
            Fotograma(18f, camara(40f, 0f, 1.3f, 0f), archivo = 1f, lluvia = 0.2f),
        ),
        subtitulos = listOf(
            Subtitulo(0.5f, 6.5f, Voz.VISOR, "Analista: escribe un carácter y enfócalo para leerlo."),
            Subtitulo(7f, 11.8f, Voz.VISOR, "Tres respuestas correctas lo expulsan."),
            Subtitulo(13f, 17.5f, Voz.TITULO, "COMIENZA"),
        ),
    ),
)
