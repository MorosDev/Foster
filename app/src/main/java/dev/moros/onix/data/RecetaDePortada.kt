package dev.moros.onix.data

import kotlinx.serialization.Serializable

/**
 * Una portada animada a mano, en puros datos: qué pedazos tiene ([zonas]) y qué hace cada uno ([piezas]). No trae ni la imagen ni código: los pedazos se sacan de la
 * portada que ya está en el celular, y lo que sabe hacer cada pieza viene en la app. Por eso una nueva puede llegar sin actualizarla. Los lugares van de 0 a 1, de izquierda a
 * derecha y de arriba hacia abajo.
 */
@Serializable
data class RecetaDePortada(
    /** Con lo que se apunta: no cambiarla. */
    val clave: String,
    val titulo: String,
    val artista: String,
    /** Qué se mueve, en un renglón. */
    val que: String = "",
    /** Cómo se ve la portada en 8 × 8 colores ([FirmaDePortada]): así se reconoce en cualquier canción del disco y venga de donde venga. */
    val firma: String,
    /** El motor que necesita: una app más vieja que la receta se la salta. */
    val motor: Int = 1,
    val zonas: Map<String, Zona> = emptyMap(),
    val piezas: List<Pieza>,
    /** Por dónde pasa la pluma si la portada se escribe sola ([TipoPieza.ESCRIBE]): cada trazo son sus pares (x, y), en el orden en que se escriben. */
    val trazos: List<List<Float>> = emptyList(),
    /** Dibujos por segundo; 0 = los de siempre. Con ocho se ve como caricatura hecha a mano, y al celular le cuesta la cuarta parte. */
    val cuadros: Int = 0,
) {
    /** Las zonas en orden: su número es el lugar que ocupan en la imagen de las zonas. */
    val nombresDeZonas: List<String> get() = zonas.keys.toList()
    /** Las que se despegan del fondo: donde estaban hay que rellenar. */
    val sueltas: Set<String> get() = piezas.filter { TipoPieza.de(it.tipo)?.despega == true && !it.queda }.map { it.zona }.toSet() - ""
    val seEscribe: Boolean get() = piezas.any { it.tipo == TipoPieza.ESCRIBE.clave }
    /** Lo que tarda en escribirse. */
    val segundosDeEscribir: Float get() = piezas.firstOrNull { it.tipo == TipoPieza.ESCRIBE.clave }?.cuanto?.coerceIn(2f, 20f) ?: 0f
    val seEntiende: Boolean
        get() = motor <= MOTOR && clave.isNotEmpty() && FirmaDePortada.leer(firma) != null && zonas.size <= MAX_ZONAS && zonas.values.all { it.sana } &&
            (!seEscribe || trazos.isNotEmpty()) && trazos.size <= 60 && trazos.sumOf { it.size } <= 4000 && trazos.all { t -> t.size >= 4 && t.size % 2 == 0 && t.all { it.isFinite() && it in 0f..1f } } &&
            cuadros in 0..30 && piezas.size in 1..MAX_PIEZAS && piezas.all { p -> TipoPieza.de(p.tipo) != null && (p.zona.isEmpty() || p.zona in zonas) && p.sana }

    companion object {
        const val MOTOR = 4
        const val MAX_ZONAS = 12
        const val MAX_PIEZAS = 24
    }
}

/**
 * Un pedazo de la portada: lo que queda dentro de [figuras] y, si se dice, además es de ciertos colores. Se afina con abrir, cerrar, crecer y suavizar, en milésimas
 * del ancho.
 */
@Serializable
data class Zona(
    /** Cada figura es una lista de números: tres o más pares (x, y) son un polígono; con `[cx, cy, rx, ry, giro]` sale un óvalo. Vacío = toda la portada. */
    val figuras: List<List<Float>> = emptyList(),
    /** Figuras que se le quitan. */
    val menos: List<List<Float>> = emptyList(),
    /** Otras zonas que se le quitan (ya terminadas). */
    val sin: List<String> = emptyList(),
    /** Colores que sí: `[r, g, b, qué tan lejos]`, de 0 a 255. */
    val colores: List<List<Float>> = emptyList(),
    /** Colores que no, con las mismas cuentas. */
    val noColores: List<List<Float>> = emptyList(),
    /** Qué tan claro: `[desde, hasta]`, de 0 a 1. */
    val luz: List<Float> = emptyList(),
    /** Solo las manchas más grandes; 0 = todas. */
    val grandes: Int = 0,
    val cierra: Int = 0,
    val abre: Int = 0,
    val tapaHoyos: Boolean = false,
    /** Negativo = se encoge. */
    val crece: Int = 0,
    val suave: Int = 0,
    /**
     * Para una que se despega: de dónde se copia lo que va en su hueco. Con dos números, a cuánto de ella; con tres, `[x, y, giro]`, dándole la vuelta alrededor de
     * (x, y), para lo que es redondo o tiene rayos. Sin esto se rellena con el color de alrededor.
     */
    val parche: List<Float> = emptyList(),
    /** Para una que se despega de un fondo punteado con dos colores, como de imprenta: cuáles son, `[r, g, b, r, g, b]`. Su hueco se puntea igual. */
    val tintas: List<Float> = emptyList(),
) {
    /** Que no le pida al celular un trabajo sin fin. */
    val sana: Boolean
        get() = (figuras + menos).let { f -> f.size <= 40 && f.sumOf { it.size } <= 1000 && f.all { n -> n.all { it.isFinite() && it in -3f..7f } } } &&
            listOf(cierra, abre, crece, suave).all { it in -80..100 } && listOf(luz, parche, tintas).all { l -> l.all { it.isFinite() } } && (colores + noColores).size <= 20
}

/** Lo que hace un pedazo. Qué significa cada número lo dice [TipoPieza]; el que no se usa no se escribe. */
@Serializable
data class Pieza(
    val tipo: String,
    val zona: String = "",
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val cuanto: Float = 0f,
    /** Cuánto responde al golpe de la canción. */
    val golpe: Float = 0f,
    val ritmo: Float = 1f,
    val fase: Float = 0f,
    val radio: Float = 0.2f,
    val alto: Float = 0f,
    val giro: Float = 0f,
    val kx: Float = 0f,
    val ky: Float = 0f,
    val color: List<Float> = listOf(255f, 255f, 255f),
    val otro: List<Float> = listOf(0f, 0f, 0f),
    val modo: String = "respira",
    /** De una que se despega: no deja hueco, y se pinta ya sin lo que llevaba encima. Para algo grande con cosas suyas que también se despegan. */
    val queda: Boolean = false,
    /** Varios lugares para lo mismo, de varios números cada uno: los dobleces de un papel o las letras de un letrero. */
    val lugares: List<Float> = emptyList(),
) {
    val sana: Boolean
        get() = listOf(x, y, dx, dy, cuanto, golpe, ritmo, fase, radio, alto, giro, kx, ky).all { it.isFinite() && it in -1000f..1000f } &&
            listOf(color, otro).all { c -> c.size == 3 && c.all { it in 0f..255f } } && ModoDeLuz.de(modo) != null &&
            lugares.size <= 90 && lugares.size % (TipoPieza.de(tipo)?.porLugar ?: 1) == 0 && lugares.all { it.isFinite() && it in -1000f..1000f }
}

/** Lo que sabe hacer una pieza. [clave] va escrita en las recetas: no cambiarla. */
enum class TipoPieza(val clave: String, /** Cambia de lugar lo que ya está; las demás pintan encima, en el orden en que vienen. */ val acomoda: Boolean = false,
    /** Se lleva su pedazo de la portada a otro lado: donde estaba queda el fondo. */ val despega: Boolean = false,
) {
    /** Se ladea alrededor de (x, y): palmeras, flores, cabello. `kx` = cuánto se retrasa la punta; `alto` = hasta qué distancia (0 = toda su zona). */
    MECE("mece", true),
    /** Crece y regresa desde (x, y) con el golpe. */
    LATE("late", true),
    /** Se deforma como agua, calor o tela: hasta (dx, dy), con ondas `kx` a lo ancho y `ky` a lo alto. */
    ONDULA("ondula", true),
    /** Brinca hasta (dx, dy) con el golpe. */
    BRINCA("brinca", true),
    /** Se estira a lo alto desde la altura `y`, como una onda de sonido: `kx` = de qué largo es la ola que la recorre. */
    ESTIRA("estira", true),
    /** Lo de atrás se ladea hasta `giro` alrededor de (x, y), como un sol con rayos. Fuera de `radio` × `alto` se sigue el mismo rayo: así no jala el marco. */
    RUEDA("rueda", true),
    /** Quien se mueve es la cámara: entra `cuanto` y se asoma (dx, dy); una vuelta completa dura `ritmo` segundos. `kx` = a qué distancia mira y `ky` = a cuál está el fondo. */
    CAMARA("camara", true),
    /** El trazo tiembla como si cada dibujo se volviera a calcar: hasta `cuanto`, con ondas de `kx`. */
    CALCA("calca", true),
    /** Se encoge y se estira `cuanto` desde (x, y) con cada tic del reloj, y junta aire antes de soltarlo. */
    APLASTA("aplasta", true),
    /** Rebota (dx, dy) con cada tic, más en `x` y nada a `radio` de ahí: un cable agarrado de las puntas. */
    REBOTA("rebota", true),
    /** Lo que hay fluye sin fin hacia (dx, dy): nubes, humo, arena. */
    CORRE("corre"),
    /** Se despega del fondo y flota: se mueve (dx, dy), se ladea `giro` alrededor de (x, y) y crece `golpe`. `kx` = cuánto se dobla la punta; `alto` = hasta qué
     * distancia de (x, y) (0 = toda su zona): así varias cosas de una misma zona flotan cada quien por su lado. */
    SUELTA("suelta", despega = true),
    /** Un fuelle que se abre hacia arriba: va de `y` hasta `alto` más arriba, y lo que tiene encima sube con él hasta `dy`. */
    FUELLE("fuelle"),
    /** Da vueltas sin parar alrededor de (x, y): discos, ruedas, hélices. `radio` × `alto` ladeado `giro` si se ve de lado; `ritmo` = qué tan rápido. */
    GIRA("gira"),
    /** Se queda quieta, encima de lo que corre detrás. */
    ENCIMA("encima"),
    /** Una luz redonda en (x, y). */
    LUZ("luz"),
    /** El pedazo se enciende con su propio color: letreros, focos, lumbre. */
    PRENDE("prende"),
    /** Chispitas de luz que van y vienen: agua, metal. `kx` y `ky` = qué tan finas. */
    RELUCE("reluce"),
    /** Una luz angosta que lo recorre hacia (dx, dy). */
    RECORRE("recorre"),
    /** El haz de un faro que da la vuelta en (x, y). `cuanto` = qué tan fuerte; `radio` = qué tan largo. */
    FARO("faro"),
    /** Rayos que giran alrededor de (x, y). `kx` = cuántos. */
    RAYOS("rayos"),
    /** Cositas que vuelan hacia (dx, dy): brasas, burbujas, polvo. `kx` = cuántas a lo ancho; `radio` = su tamaño. */
    VUELA("vuela"),
    /** Rayitas de lluvia que caen hacia (dx, dy), más rápido mientras más grande sea. `kx` = cuántas a lo ancho; `radio` = qué tan largas. */
    LLUEVE("llueve"),
    /** Estrellas quietas que titilan. `kx` = cuántas a lo ancho. */
    TITILA("titila"),
    /** Un párpado: óvalo en (x, y) de `radio` × `alto`, ladeado `giro`, con `color` de piel y `otro` de raya. `ritmo` = segundos entre uno y otro. */
    PARPADEA("parpadea"),
    /** Una cosa a su distancia de la cámara: `alto` = qué tan cerca (0 lejos, 1 pegada) y `ky` = cuánto más cerca mientras más abajo, para el piso. Van de lejos a cerca. */
    CAPA("capa", despega = true),
    /**
     * Un papel recortado: está a `alto` de lo de abajo, hace sombra, se le ve el canto y se ladea `giro` alrededor de (x, y). `lugares` = sus dobleces, de nueve en nueve: por
     * dónde pasa la línea (x, y), hacia dónde se levanta (dx, dy), cuánto siempre, cuánto más, ritmo, fase y qué tan largo es lo que se levanta; `radio` = qué tan suave dobla. `cuanto` = una ola de `ky` que lo recorre a `kx`.
     */
    PAPEL("papel", despega = true),
    /** Lo de su zona se escribe solo, con una pluma de luz, siguiendo los trazos de la receta. `cuanto` = segundos que tarda. */
    ESCRIBE("escribe", despega = true),
    /** Una tapa con bisagra en (x, y): cada tres tics se cierra `cuanto` y se vuelve a abrir. `giro` = hacia dónde queda parada. */
    BISAGRA("bisagra", despega = true),
    /** Letras sueltas (`lugares` = x, y y la mitad de su ancho y de su alto) que tiemblan `giro` cada quien por su lado y brincan `dy` por turnos. */
    LETRAS("letras", despega = true),
    /** Tapa su zona con lo que hay a (dx, dy) de ahí: para borrar algo que se vuelve a dibujar. */
    REMIENDA("remienda"),
    /** Una manecilla de tinta en (x, y) que da un salto de 30° por tic. La carátula mide `radio` × `alto`, ladeada `giro`; `cuanto` = en qué ángulo empieza. */
    MANECILLA("manecilla"),
    /** Tres rayitas de tinta que salen de (x, y) con cada tic, a `radio` de ahí y de `alto` de largo, hacia `giro`. */
    RAYITAS("rayitas"),
    /** La tinta engorda y adelgaza `cuanto` de un dibujo a otro. */
    TINTA("tinta");

    /** De cuántos números es cada uno de sus lugares. */
    val porLugar: Int get() = when (this) { PAPEL -> 9; LETRAS -> 4; else -> 1 }

    companion object { fun de(clave: String) = entries.firstOrNull { it.clave == clave } }
}

/** Cómo sube y baja una luz. */
enum class ModoDeLuz(val clave: String) {
    RESPIRA("respira"), LUMBRE("lumbre"), RAYO("rayo"), GOLPE("golpe"), FIJA("fija");

    companion object { fun de(clave: String) = entries.firstOrNull { it.clave == clave } }
}

/** Una portada vista en 8 × 8 colores. Dos copias de la misma dan casi lo mismo aunque una venga de internet y la otra adentro del archivo. */
internal object FirmaDePortada {
    const val LADO = 8
    /** Lo más distintas que pueden ser dos copias de la misma, en promedio por color (0..255). */
    const val PARECIDAS = 9f

    /** [px] = la portada en 8 × 8 puntos. */
    fun de(px: IntArray): String = buildString(LADO * LADO * 6) { for (p in px) append(((p and 0xFFFFFF) or 0x1000000).toString(16).substring(1)) }

    fun leer(firma: String): IntArray? = if (firma.length != LADO * LADO * 6) null else runCatching { IntArray(LADO * LADO) { firma.substring(it * 6, it * 6 + 6).toInt(16) } }.getOrNull()

    /** De una portada de [n] × [n] puntos (múltiplo de [LADO]) a sus colores promedio. */
    fun promedio(px: IntArray, n: Int): IntArray {
        val c = n / LADO
        return IntArray(LADO * LADO) { i ->
            val suma = IntArray(3)
            for (y in 0 until c) for (x in 0 until c) { val p = px[(i / LADO * c + y) * n + i % LADO * c + x]; for (k in 0..2) suma[k] += (p shr (16 - 8 * k)) and 0xFF }
            var o = 0
            for (k in 0..2) o = o or ((suma[k] + c * c / 2) / (c * c) shl (16 - 8 * k))
            o
        }
    }

    fun distancia(a: IntArray, b: IntArray): Float {
        var s = 0
        for (i in a.indices) for (c in 0..2) s += kotlin.math.abs(((a[i] shr (8 * c)) and 0xFF) - ((b[i] shr (8 * c)) and 0xFF))
        return s / (a.size * 3f)
    }
}
