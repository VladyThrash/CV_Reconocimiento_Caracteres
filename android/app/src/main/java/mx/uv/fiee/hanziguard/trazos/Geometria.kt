package mx.uv.fiee.hanziguard.trazos

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * Convierte los datos de Make Me a Hanzi (contorno SVG y recorrido de cada trazo) en un modelo 3D:
 * cara frontal triangulada y paredes laterales. Sin dependencias de Android.
 *
 * Cada vértice lleva x, y, z, la normal y su avance (0 a 1) a lo largo del recorrido, con el que
 * el trazo se revela poco a poco en el orden en que se escribe.
 */

data class Punto(val x: Float, val y: Float)

class GeometriaTrazo(
    /** Vértices intercalados de [PASO] flotantes; primero la cara frontal y después las paredes. */
    val vertices: FloatArray,
    val verticesFrente: Int,
    /** Longitud del recorrido, en unidades del cuadro del carácter. */
    val longitud: Float,
) {
    val total: Int get() = vertices.size / PASO
}

class GeometriaCaracter(val caracter: String, val trazos: List<GeometriaTrazo>) {
    val linea = LineaDeTiempo(trazos.map { LineaDeTiempo.duracionDe(it.longitud) })
}

const val PASO = 7
private const val PROFUNDIDAD = 0.14f
/** Separación en z entre trazos, para que los cruces no parpadeen. */
private const val ESCALON = 0.0004f
private const val ARISTA_MAXIMA = 0.045f
private const val PUNTOS_MINIMOS = 0.004f
/** Los contornos sobresalen de los extremos del recorrido más o menos medio grosor. */
private const val EXTENSION = 0.05f

/** Las coordenadas de la fuente van de (0, 900) arriba a (1024, -124) abajo. */
fun normalizar(x: Float, y: Float) = Punto((x - 512f) / 1024f, (y - 388f) / 1024f)

fun construir(caracter: String, contornos: List<String>, medianas: List<List<Punto>>): GeometriaCaracter {
    require(contornos.isNotEmpty() && contornos.size == medianas.size) { "Datos de trazos incompletos" }
    return GeometriaCaracter(caracter, contornos.indices.map { construirTrazo(contornos[it], medianas[it], it) })
}

private fun construirTrazo(contorno: String, mediana: List<Punto>, indice: Int): GeometriaTrazo {
    val borde = subdividir(poligono(contorno))
    val recorrido = Recorrido(mediana)
    val frente = PROFUNDIDAD / 2 + indice * ESCALON
    val fondo = -PROFUNDIDAD / 2
    val salida = Flotantes()

    fun vertice(p: Punto, z: Float, nx: Float, ny: Float, nz: Float) {
        salida.agregar(p.x, p.y, z, nx, ny, nz, recorrido.avance(p))
    }

    fun cara(a: Punto, b: Punto, c: Punto) {
        val ab = distancia(a, b)
        val bc = distancia(b, c)
        val ca = distancia(c, a)
        val mayor = maxOf(ab, bc, ca)
        // Los triángulos grandes se parten para que el avance interpolado siga el recorrido
        if (mayor > ARISTA_MAXIMA * 1.5f) {
            when (mayor) {
                ab -> medio(a, b).let { cara(a, it, c); cara(it, b, c) }
                bc -> medio(b, c).let { cara(a, b, it); cara(a, it, c) }
                else -> medio(c, a).let { cara(a, b, it); cara(it, b, c) }
            }
        } else {
            for (p in listOf(a, b, c)) vertice(p, frente, 0f, 0f, 1f)
        }
    }

    val indices = triangular(borde)
    for (i in indices.indices step 3) cara(borde[indices[i]], borde[indices[i + 1]], borde[indices[i + 2]])
    val verticesFrente = salida.tamano / PASO

    for (i in borde.indices) {
        val a = borde[i]
        val b = borde[(i + 1) % borde.size]
        val largo = distancia(a, b)
        if (largo <= 0f) continue
        // El contorno está en sentido antihorario: la normal hacia fuera queda a la derecha
        val nx = (b.y - a.y) / largo
        val ny = -(b.x - a.x) / largo
        vertice(a, frente, nx, ny, 0f); vertice(a, fondo, nx, ny, 0f); vertice(b, fondo, nx, ny, 0f)
        vertice(a, frente, nx, ny, 0f); vertice(b, fondo, nx, ny, 0f); vertice(b, frente, nx, ny, 0f)
    }
    return GeometriaTrazo(salida.copia(), verticesFrente, recorrido.longitud)
}

/** Interpreta las órdenes M, L, Q, C y Z de la fuente. Devuelve el contorno en sentido antihorario. */
fun poligono(trazado: String): List<Punto> {
    val piezas = trazado.split(' ', ',').filter { it.isNotEmpty() }
    val puntos = ArrayList<Punto>()
    var i = 0
    var actual = Punto(0f, 0f)

    fun leer(): Punto = normalizar(piezas[i++].toFloat(), piezas[i++].toFloat())

    fun agregar(p: Punto) {
        if (puntos.isEmpty() || distancia(puntos.last(), p) > PUNTOS_MINIMOS) puntos.add(p)
    }

    while (i < piezas.size) {
        when (val orden = piezas[i++]) {
            "M", "L" -> {
                actual = leer()
                agregar(actual)
            }
            "Q" -> {
                val control = leer()
                val fin = leer()
                for (paso in 1..6) {
                    val t = paso / 6f
                    val u = 1f - t
                    agregar(
                        Punto(
                            u * u * actual.x + 2 * u * t * control.x + t * t * fin.x,
                            u * u * actual.y + 2 * u * t * control.y + t * t * fin.y,
                        ),
                    )
                }
                actual = fin
            }
            "C" -> {
                val c1 = leer()
                val c2 = leer()
                val fin = leer()
                for (paso in 1..9) {
                    val t = paso / 9f
                    val u = 1f - t
                    agregar(
                        Punto(
                            u * u * u * actual.x + 3 * u * u * t * c1.x + 3 * u * t * t * c2.x + t * t * t * fin.x,
                            u * u * u * actual.y + 3 * u * u * t * c1.y + 3 * u * t * t * c2.y + t * t * t * fin.y,
                        ),
                    )
                }
                actual = fin
            }
            "Z" -> Unit
            else -> throw IllegalArgumentException("Orden de trazado desconocida: $orden")
        }
    }
    if (puntos.size > 1 && distancia(puntos.first(), puntos.last()) <= PUNTOS_MINIMOS) puntos.removeAt(puntos.lastIndex)
    return if (area(puntos) < 0f) puntos.asReversed().toList() else puntos
}

/** Área con signo: positiva si el contorno gira en sentido antihorario. */
fun area(puntos: List<Punto>): Float {
    var suma = 0.0
    for (i in puntos.indices) {
        val a = puntos[i]
        val b = puntos[(i + 1) % puntos.size]
        suma += a.x.toDouble() * b.y - b.x.toDouble() * a.y
    }
    return (suma / 2).toFloat()
}

/** Triangulación por recorte de orejas de un contorno antihorario. Devuelve índices de tres en tres. */
fun triangular(puntos: List<Punto>): IntArray {
    if (puntos.size < 3) return IntArray(0)
    val restantes = MutableList(puntos.size) { it }
    val salida = ArrayList<Int>((puntos.size - 2) * 3)

    fun giro(a: Punto, b: Punto, c: Punto) = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)

    fun esOreja(i: Int): Boolean {
        val n = restantes.size
        val a = puntos[restantes[(i + n - 1) % n]]
        val b = puntos[restantes[i]]
        val c = puntos[restantes[(i + 1) % n]]
        if (giro(a, b, c) <= 0f) return false
        return restantes.none { j ->
            val p = puntos[j]
            p != a && p != b && p != c && giro(a, b, p) >= 0f && giro(b, c, p) >= 0f && giro(c, a, p) >= 0f
        }
    }

    var desde = 0
    while (restantes.size > 3) {
        var elegido = -1
        for (k in restantes.indices) {
            val i = (desde + k) % restantes.size
            if (esOreja(i)) {
                elegido = i
                break
            }
        }
        // Contornos que se cruzan consigo mismos: se recorta el vértice más convexo y se sigue
        if (elegido < 0) {
            val n = restantes.size
            elegido = restantes.indices.maxBy {
                giro(puntos[restantes[(it + n - 1) % n]], puntos[restantes[it]], puntos[restantes[(it + 1) % n]])
            }
        }
        val n = restantes.size
        salida.add(restantes[(elegido + n - 1) % n])
        salida.add(restantes[elegido])
        salida.add(restantes[(elegido + 1) % n])
        restantes.removeAt(elegido)
        desde = (elegido + restantes.size - 1) % restantes.size
    }
    salida.addAll(restantes)
    return salida.toIntArray()
}

private fun subdividir(puntos: List<Punto>): List<Punto> {
    val salida = ArrayList<Punto>(puntos.size)
    for (i in puntos.indices) {
        val a = puntos[i]
        val b = puntos[(i + 1) % puntos.size]
        val partes = ceil(distancia(a, b) / ARISTA_MAXIMA).toInt().coerceAtLeast(1)
        for (k in 0 until partes) {
            val t = k.toFloat() / partes
            salida.add(Punto(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
        }
    }
    return salida
}

private fun distancia(a: Punto, b: Punto) = hypot(b.x - a.x, b.y - a.y)

private fun medio(a: Punto, b: Punto) = Punto((a.x + b.x) / 2, (a.y + b.y) / 2)

/** Recorrido de un trazo, prolongado en sus extremos hasta cubrir las puntas del contorno. */
private class Recorrido(mediana: List<Punto>) {
    private val puntos: List<Punto>
    private val acumulado: FloatArray
    val longitud: Float

    init {
        require(mediana.isNotEmpty()) { "Trazo sin recorrido" }
        puntos = if (mediana.size < 2) {
            listOf(mediana[0], Punto(mediana[0].x + EXTENSION, mediana[0].y))
        } else {
            listOf(prolongar(mediana[1], mediana[0])) + mediana.subList(1, mediana.size - 1) +
                prolongar(mediana[mediana.size - 2], mediana.last())
        }
        acumulado = FloatArray(puntos.size)
        for (i in 1 until puntos.size) acumulado[i] = acumulado[i - 1] + distancia(puntos[i - 1], puntos[i])
        longitud = acumulado.last()
    }

    private fun prolongar(desde: Punto, hasta: Punto): Punto {
        val largo = distancia(desde, hasta)
        if (largo <= 0f) return hasta
        val factor = (largo + EXTENSION) / largo
        return Punto(desde.x + (hasta.x - desde.x) * factor, desde.y + (hasta.y - desde.y) * factor)
    }

    /** Fracción del recorrido que corresponde al punto más cercano a [p]. */
    fun avance(p: Punto): Float {
        var mejor = Float.MAX_VALUE
        var posicion = 0f
        for (i in 1 until puntos.size) {
            val a = puntos[i - 1]
            val dx = puntos[i].x - a.x
            val dy = puntos[i].y - a.y
            val largo2 = dx * dx + dy * dy
            val t = if (largo2 > 0f) (((p.x - a.x) * dx + (p.y - a.y) * dy) / largo2).coerceIn(0f, 1f) else 0f
            val d = abs(p.x - a.x - dx * t).let { ex -> val ey = p.y - a.y - dy * t; ex * ex + ey * ey }
            if (d < mejor) {
                mejor = d
                posicion = acumulado[i - 1] + (acumulado[i] - acumulado[i - 1]) * t
            }
        }
        return if (longitud > 0f) posicion / longitud else 0f
    }
}

/** Arreglo de flotantes que crece, para no guardar cada número como objeto. */
private class Flotantes {
    private var datos = FloatArray(1024)
    var tamano = 0
        private set

    fun agregar(vararg valores: Float) {
        if (tamano + valores.size > datos.size) datos = datos.copyOf(datos.size * 2)
        valores.copyInto(datos, tamano)
        tamano += valores.size
    }

    fun copia() = datos.copyOf(tamano)
}
