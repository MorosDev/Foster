package dev.moros.onix.grimorio

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import java.time.LocalDate
import java.time.MonthDay

/**
 * EL ARTE DEL GRIMORIO. Son imágenes que van dentro de la app (res/drawable-nodpi), fijas: nadie las cambia
 * y no salen de las portadas. El código las busca POR NOMBRE, así que para agregar o cambiar una basta con poner el
 * archivo con su nombre (webp, png o jpg) y volver a compilar; si falta, sale un relleno vino oscuro.
 *
 *   grimorio_tira_<estación>      tarjeta de Inicio y Biblioteca (horizontal ~4:1): otono, invierno, primavera, verano
 *   grimorio_tira_<especial>      la tira en fechas especiales: navidad, lirios
 *   grimorio_mes_<01..12>         portada de cada mes (cuadrada): arriba en la página del día y en las cartas
 *   grimorio_paginas_<01..>       fondos de Páginas (vertical): uno AL AZAR cada mes, sin repetir en el año si hay ≥12;
 *                                 para más variedad basta con agregar más números
 *   grimorio_paginas_<especial>   fondo de Páginas en una fecha especial (ver [especial])
 *   grimorio_fondo_<pantalla>     fondo FIJO de cada pantalla (indice, pagina, sellos, capsulas, recuerdos, estadisticas,
 *                                 cerrado); grimorio_fondo_<especial> y grimorio_fondo_<pantalla>_<especial> en fechas
 *                                 especiales; si no hay, grimorio_fondo
 *   grimorio_reproductor_<estación>  fondo de su reproductor (muy alargado ~4.7:1)
 *   grimorio_marco_<estación>    marco de las cartas de Páginas (fondo negro: se compone en "screen"); si no hay, uno dibujado
 *   grimorio_sello_<id>           arte de cada sello (cuadrado); ids en [Sello]
 *   grimorio_capitulo_<id>        círculo de cada capítulo del Índice; ids en [Capitulo]
 *   grimorio_cerrado              ilustración del Grimorio cerrado
 */
object ArteGrimorio {
    enum class Estacion(val id: String) { PRIMAVERA("primavera"), VERANO("verano"), OTONO("otono"), INVIERNO("invierno") }

    /** Estaciones astronómicas (hemisferio norte): 21 mar, 21 jun, 22 sep, 21 dic. */
    fun estacion(dia: LocalDate): Estacion {
        val md = MonthDay.from(dia)
        return when {
            md >= MonthDay.of(12, 21) || md < MonthDay.of(3, 21) -> Estacion.INVIERNO
            md < MonthDay.of(6, 21) -> Estacion.PRIMAVERA
            md < MonthDay.of(9, 22) -> Estacion.VERANO
            else -> Estacion.OTONO
        }
    }

    /**
     * Fechas especiales (los fondos fijos solo cambian en fechas así). Si para esa fecha no hay arte, se usa el
     * de siempre. El aniversario es el de la primera página de tu Grimorio.
     *   san_valentin 14 feb · halloween 31 oct · muertos 1 – 2 nov (Día de Muertos) · navidad 24 – 25 dic ·
     *   anio_nuevo 31 dic – 1 ene · aniversario
     */
    fun especial(dia: LocalDate, inicio: LocalDate? = Grimorio.meta.value.inicio?.let { LocalDate.parse(it) }): String? {
        val md = MonthDay.from(dia)
        return when {
            inicio != null && dia != inicio && MonthDay.from(inicio) == md -> "aniversario"
            md == MonthDay.of(2, 14) -> "san_valentin"
            md == MonthDay.of(10, 31) -> "halloween"
            md == MonthDay.of(11, 1) || md == MonthDay.of(11, 2) -> "muertos"
            md == MonthDay.of(12, 24) || md == MonthDay.of(12, 25) -> "navidad"
            md == MonthDay.of(12, 31) || md == MonthDay.of(1, 1) -> "anio_nuevo"
            else -> null
        }
    }

    fun tira(dia: LocalDate, inicio: LocalDate?): List<String> =
        listOfNotNull(
            especial(dia, inicio)?.let { "grimorio_tira_" + if (it == "aniversario") "lirios" else it },
            "grimorio_tira_${estacion(dia).id}",
        )

    fun mes(dia: LocalDate): List<String> = listOf("grimorio_mes_%02d".format(dia.monthValue))
    /** Cuántos fondos de Páginas hay (grimorio_paginas_01, 02, …; se cuentan hasta que falte uno). */
    @Volatile private var cuantosPaginas = -1

    /** El fondo de Páginas de este mes: el año se revuelve con una semilla fija y a cada mes le toca uno. */
    fun paginas(context: Context, dia: LocalDate): List<String> {
        if (cuantosPaginas < 0) cuantosPaginas = (1..99).takeWhile { drawable(context, listOf("grimorio_paginas_%02d".format(it))) != 0 }.size
        val n = cuantosPaginas
        // En fecha especial el fondo de esa fecha cubre TODO el Grimorio ese día (también Páginas y su reproductor).
        val e = especial(dia)?.let { listOf("grimorio_paginas_$it", "grimorio_fondo_$it") }.orEmpty()
        if (n == 0) return e + fondo(dia, "paginas")
        val orden = (1..n).shuffled(kotlin.random.Random(dia.year * 31 + 7))
        return e + listOf("grimorio_paginas_%02d".format(orden[(dia.monthValue - 1) % n])) + fondo(dia, "paginas")
    }

    /**
     * El fondo FIJO de una pantalla del Grimorio ([pantalla]: indice, pagina, sellos, capsulas, recuerdos,
     * estadisticas, cerrado). Orden: el de esa pantalla en la fecha especial → el de la fecha → el de la pantalla →
     * grimorio_fondo.
     */
    fun fondo(dia: LocalDate, pantalla: String? = null): List<String> {
        val e = especial(dia)
        return listOfNotNull(
            if (e != null && pantalla != null) "grimorio_fondo_${pantalla}_$e" else null,
            e?.let { "grimorio_fondo_$it" },
            pantalla?.let { "grimorio_fondo_$it" },
            "grimorio_fondo",
        )
    }
    fun reproductor(dia: LocalDate): List<String> = listOf("grimorio_reproductor_${estacion(dia).id}", "grimorio_reproductor")
    /** Marco de las cartas de Páginas, por estación (fondo negro → se compone en "screen"). */
    fun marco(dia: LocalDate): List<String> = listOf("grimorio_marco_${estacion(dia).id}", "grimorio_marco")
    fun sello(s: Sello): List<String> = listOf("grimorio_sello_${s.id}")
    fun capitulo(c: Capitulo): List<String> = listOf("grimorio_capitulo_${c.id}")

    private val ids = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** El primer nombre que exista entre [nombres]; 0 si ninguno. */
    @SuppressLint("DiscouragedApi")
    fun drawable(context: Context, nombres: List<String>): Int {
        for (n in nombres) {
            val id = ids.getOrPut(n) { context.resources.getIdentifier(n, "drawable", context.packageName) }
            if (id != 0) return id
        }
        return 0
    }
}

/**
 * Colores FIJOS del Grimorio (no los toca el tema). Todo el paquete grimorio lee de aquí: nada escrito a mano en las
 * pantallas, para que algún día se pueda guardar como parte de un tema.
 */
object ColoresGrimorio {
    val fondo = Color(0xFF0A0607)
    val superficie = Color(0xFF120A0B)
    val vino = Color(0xFF7A1E24)
    val vinoOscuro = Color(0xFF3A1418)
    val vinoBorde = Color(0xFF4A1A20)
    val texto = Color(0xFFDEDEDE)
    val tenue = Color(0xFF8A8A8A)
    val apagado = Color(0xFF5E5656)
    val progreso = Color(0xFFB05A60)
    val icono = Color(0xFFBDBDBD)
    val linea = Color(0xFF2A1517)
    val romano = Color(0xFF6A4A4E)
    val vinoMedio = Color(0xFF6A2228)
    val vinoProfundo = Color(0xFF3A1216)
    val textoCalido = Color(0xFFBDB0B0)
    val hecho = Color(0xFF8A6A6E)
    val lineaGris = Color(0xFF3A2A2C)
    val pendiente = Color(0xFF3A2024)
    val grisOscuro = Color(0xFF1E1E1E)
    val barraVelada = Color(0xFF1E1416)
    val barraVeladaCorta = Color(0xFF181012)
    val blanco = Color(0xFFEDEDED)
    val rojo = Color(0xFFB3202A)
    val textoSuave = Color(0xFFA89A9A)
    val textoSuave2 = Color(0xFF9A8A8A)
    val textoSuave3 = Color(0xFF8A7A7A)
    val ciruela = Color(0xFF3B1A28)
    val gris = Color(0xFF2A2A2A)
    val rellenoArriba = Color(0xFF2A0E12)
    val superficie2 = Color(0xFF1E1214)
    val rellenoAbajo = Color(0xFF0E0708)
    val fondo2 = Color(0xFF0C0708)
    val fondo3 = Color(0xFF0A0808)
    val fondo4 = Color(0xFF0A0606)
    val velo = Color(0xFF0C0C0E)
    val negro = Color(0xFF000000)
    val noche = Color(0xFF050303)
    val sombra = Color(0xFF0B0808)
    val superficie3 = Color(0xFF141012)
    val superficie4 = Color(0xFF120808)
    val superficie5 = Color(0xFF1A0A0C)
    val vinoSombra = Color(0xFF3C0C10)

    // ── Reproductor "Sello" ──
    /** Lacre: brillo, cuerpo y sombra; [lacreHundido] = lo grabado (la Ó, el aro). */
    val lacreClaro = Color(0xFFB3283C)
    val lacre = Color(0xFF8B1A2B)
    val lacreOscuro = Color(0xFF4E0A15)
    val lacreHundido = Color(0xFF3A0710)
    /** Las grietas del lacre al romperse. */
    val grieta = Color(0xFF1A0306)
    /** Rojo vivo del play y la canción que suena. */
    val rojoVivo = Color(0xFFC8102E)
    val corazon = Color(0xFFF0213F)
    /** Tinta: el texto principal del Sello y las líneas que tapan el título de una canción por descubrir. */
    val tinta = Color(0xFFECE6E1)
    val tintaTenue = Color(0xFFA99F9A)
    val tintaApagada = Color(0xFF7D736F)
    /** Los versos ya cantados (tinta seca). */
    val sepia = Color(0xFFC9A98A)
    /** La luz de vela detrás del sello y el velo vino de las orillas. */
    val vela = Color(0xFFFFB362)
    val veloVino = Color(0xFF2A070D)
    val baseSello = Color(0xFF120D0F)
}

/**
 * Una imagen del Grimorio por nombre (ver [ArteGrimorio]); si no existe todavía, un relleno vino oscuro.
 */
@Composable
fun PinturaGrimorio(nombres: List<String>, modifier: Modifier = Modifier, escala: ContentScale = ContentScale.Crop) {
    val context = LocalContext.current
    val id = remember(nombres) { ArteGrimorio.drawable(context, nombres) }
    if (id != 0) {
        Image(painterResource(id), contentDescription = null, contentScale = escala, modifier = modifier)
    } else {
        Box(modifier.background(Brush.linearGradient(listOf(ColoresGrimorio.rellenoArriba, ColoresGrimorio.rellenoAbajo))))
    }
}
