package dev.moros.onix.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.moros.onix.R

/**
 * Las letras que se pueden elegir en Ajustes → Apariencia → Letra. Todas son libres (OFL) y van dentro de la app,
 * recortadas a nuestro alfabeto: lo que traiga otro idioma lo dibuja la letra del celular.
 *
 * [tope] = el grosor más fuerte que se usa en títulos: algunas a 800 se ven como mancha. [escala] empareja el
 * tamaño de las que dibujan más grande o más chico que las demás. [soloGrande] = no sirven para texto chico.
 * [opsz] = el tamaño óptico de las que lo traen, (títulos, texto): sin él se verían con el dibujo de cartel en todo.
 */
enum class Letra(
    val clave: String,
    val nombre: String,
    internal val res: Int,
    internal val minimo: Int,
    internal val maximo: Int,
    val tope: Int = 800,
    val escala: Float = 1f,
    val soloGrande: Boolean = false,
    internal val opsz: Pair<Float, Float>? = null,
    /** Solo un grosor: se registra en todos para que Android no la engorde a la fuerza. */
    internal val fija: Boolean = false,
    /** Qué tan extendida va (títulos, texto), en las que lo permiten: 100 es lo normal. */
    internal val ancho: Pair<Float, Float>? = null,
    /** La trae un tema con su propio diseño: no sale en la lista para escoger. */
    internal val deTema: Boolean = false,
) {
    BRICOLAGE("bricolage", "Bricolage", R.font.letra_bricolage, 200, 800, opsz = 28f to 14f),
    FIGTREE("figtree", "Figtree", R.font.letra_figtree, 300, 900),
    INTER("inter", "Inter", R.font.inter, 100, 900, opsz = 32f to 14f),
    GEIST("geist", "Geist", R.font.letra_geist, 400, 800),
    ONEST("onest", "Onest", R.font.letra_onest, 100, 900),
    RETHINK("rethink", "Rethink Sans", R.font.letra_rethink, 400, 800),
    SCHIBSTED("schibsted", "Schibsted", R.font.letra_schibsted, 400, 900),
    FAMILJEN("familjen", "Familjen", R.font.letra_familjen, 400, 700, tope = 700),
    JAKARTA("jakarta", "Plus Jakarta", R.font.letra_jakarta, 200, 800),
    DM_SANS("dmsans", "DM Sans", R.font.letra_dmsans, 100, 1000, opsz = 32f to 14f),
    HANKEN("hanken", "Hanken", R.font.letra_hanken, 100, 900),
    SPACE("space", "Space", R.font.letra_space, 300, 700, tope = 700),
    OUTFIT("outfit", "Outfit", R.font.letra_outfit, 100, 900, tope = 700),
    SORA("sora", "Sora", R.font.sora, 100, 800, tope = 700),
    MANROPE("manrope", "Manrope", R.font.manrope, 200, 800),
    UNBOUNDED("unbounded", "Unbounded", R.font.unbounded, 200, 900, tope = 700, escala = 0.82f, soloGrande = true),
    SYNE("syne", "Syne", R.font.letra_syne, 400, 800, escala = 0.95f, soloGrande = true),
    FRAUNCES("fraunces", "Fraunces", R.font.letra_fraunces, 100, 900, tope = 700, soloGrande = true, opsz = 36f to 14f),
    INSTRUMENT("instrument", "Instrument Serif", R.font.letra_instrument, 400, 400, tope = 400, escala = 1.2f, soloGrande = true, fija = true),
    ARCHIVO("archivo", "Archivo", R.font.letra_archivo, 400, 900, ancho = 114f to 100f, deTema = true);

    companion object {
        fun de(clave: String?): Letra? = entries.firstOrNull { it.clave == clave }

        /** Las de la lista de Ajustes. */
        val paraElegir: List<Letra> = entries.filterNot { it.deTema }
    }
}

/** Una combinación ya armada: títulos, texto y reproductor (igual que títulos). La letra de las canciones va aparte. */
enum class CombinacionLetra(val nombre: String, val titulos: Letra, val texto: Letra) {
    PREDETERMINADA("Predeterminada", Letra.BRICOLAGE, Letra.FIGTREE),
    COMO_ANTES("Como antes", Letra.INTER, Letra.INTER),
    LIMPIA("Limpia", Letra.GEIST, Letra.GEIST),
    REDONDA("Redonda", Letra.FIGTREE, Letra.FIGTREE),
    EDITORIAL("Editorial", Letra.SCHIBSTED, Letra.SCHIBSTED),
    BIENVENIDA("Bienvenida", Letra.UNBOUNDED, Letra.FIGTREE),
    REVISTA("Revista", Letra.INSTRUMENT, Letra.GEIST),
    ELEGANTE("Elegante", Letra.FRAUNCES, Letra.ONEST),
    EXPERIMENTAL("Experimental", Letra.SYNE, Letra.HANKEN),
    ONIX("Ónix", Letra.MANROPE, Letra.MANROPE),
}

/** Lo que eligió la persona. [reproductor] null = igual que los títulos. */
data class LetrasElegidas(
    val titulos: Letra = Letra.BRICOLAGE,
    val texto: Letra = Letra.FIGTREE,
    val reproductor: Letra? = null,
    val canciones: Letra = Letra.SORA,
) {
    val delReproductor: Letra get() = reproductor ?: titulos
    fun es(c: CombinacionLetra) = titulos == c.titulos && texto == c.texto && reproductor == null

    companion object {
        val PREDETERMINADAS = LetrasElegidas()
    }
}

object LetraFoster {
    private const val PREFS = "apariencia"

    /** Las que escogió la persona. Estado de Compose: al elegir otra, toda la app cambia al momento. */
    var propias by mutableStateOf(LetrasElegidas.PREDETERMINADAS)
        private set

    /** Las que se ven: un tema con su propio diseño trae las suyas. */
    val elegidas: LetrasElegidas get() = DisenoElegido.diseno.letras ?: propias

    fun iniciar(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val base = LetrasElegidas.PREDETERMINADAS
        val texto = Letra.de(p.getString("letra_texto", null))?.takeUnless { it.soloGrande } ?: base.texto
        propias = LetrasElegidas(
            titulos = Letra.de(p.getString("letra_titulos", null)) ?: base.titulos,
            texto = texto,
            reproductor = Letra.de(p.getString("letra_reproductor", null)),
            canciones = Letra.de(p.getString("letra_canciones", null)) ?: base.canciones,
        )
    }

    fun elegir(context: Context, nuevas: LetrasElegidas) {
        propias = nuevas
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("letra_titulos", nuevas.titulos.clave)
            .putString("letra_texto", nuevas.texto.clave)
            .putString("letra_reproductor", nuevas.reproductor?.clave)
            .putString("letra_canciones", nuevas.canciones.clave)
            .apply()
    }

    private val titulos = HashMap<Letra, FontFamily>()
    private val textos = HashMap<Letra, FontFamily>()
    private val carteles = HashMap<Letra, FontFamily>()

    /** La familia para títulos (grosor con tope y tamaño óptico de cartel). */
    fun paraTitulos(l: Letra): FontFamily = titulos.getOrPut(l) { familia(l, l.opsz?.first, l.tope, l.ancho?.first) }

    /** La de esos títulos para letras enormes: con su tamaño óptico más grande, que es más apretado y con más contraste. [f] sin cambios si no lo trae. */
    fun deCartel(f: FontFamily): FontFamily {
        val l = titulos.entries.firstOrNull { it.value === f }?.key?.takeIf { it.opsz != null } ?: return f
        return carteles.getOrPut(l) { familia(l, MUY_GRANDE, l.tope, l.ancho?.first) }
    }
    /** Pasa del máximo de todas: cada letra se queda en el suyo. */
    private const val MUY_GRANDE = 144f

    /** La familia para texto (tamaño óptico de lectura). */
    fun paraTexto(l: Letra): FontFamily = textos.getOrPut(l) { familia(l, l.opsz?.second, 1000, l.ancho?.second) }

    /** Cuánto se agranda o achica el texto en esa familia de títulos (ver [Letra.escala]); 1 si no es de aquí. */
    fun escalaDe(f: FontFamily): Float = titulos.entries.firstOrNull { it.value === f }?.key?.escala ?: 1f

    @OptIn(ExperimentalTextApi::class)
    private fun familia(l: Letra, opsz: Float?, tope: Int, ancho: Float?): FontFamily = FontFamily(
        listOf(300, 400, 500, 600, 700, 800, 900).map { w ->
            val peso = FontWeight(w)
            if (l.fija) {
                Font(l.res, weight = peso)
            } else {
                val real = w.coerceAtMost(tope).coerceIn(l.minimo, l.maximo).toFloat()
                val ajustes = buildList {
                    add(FontVariation.weight(real.toInt()))
                    if (opsz != null) add(FontVariation.Setting("opsz", opsz))
                    if (ancho != null) add(FontVariation.width(ancho))
                }
                Font(l.res, weight = peso, variationSettings = FontVariation.Settings(*ajustes.toTypedArray()))
            }
        },
    )
}

/**
 * Las pantallas del rediseño: títulos y texto con lo que eligió la persona. [reproductor] = el nombre de la canción
 * del reproductor usa su propia letra (si no eligió una, la de los títulos). [sobreLuz] = lleva detrás la luz de una portada ([sobreLuzClara]).
 */
@Composable
fun ConLetraElegida(reproductor: Boolean = false, sobreLuz: Boolean = false, content: @Composable () -> Unit) {
    val actual = Onix.current
    val l = LetraFoster.elegidas
    val tema = remember(actual, l, reproductor, sobreLuz) { conLetras(if (sobreLuz) actual.sobreLuzClara() else actual, l, reproductor) }
    ConTema(tema, content)
}

/** [actual] con las letras elegidas (para quien arma su propio tema, como las hojas o la Biblioteca). */
fun conLetras(actual: ResolvedTheme, l: LetrasElegidas = LetraFoster.elegidas, reproductor: Boolean = false): ResolvedTheme {
    val t = LetraFoster.paraTitulos(if (reproductor) l.delReproductor else l.titulos)
    return actual.copy(headingFont = t, titleFont = t, bodyFont = LetraFoster.paraTexto(l.texto))
}

/** La letra de los versos de las canciones. */
val letraDeCanciones: FontFamily get() = LetraFoster.paraTexto(LetraFoster.elegidas.canciones)
