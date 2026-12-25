package dev.moros.onix.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Calendar

/**
 * Cómo se ven los mixes por dentro. Un mix no es tuyo (lo arma Foster y cambia), así que no se elige mix por mix:
 * se elige una vez en Ajustes → Apariencia y vale para todos. La clave es texto para que un estilo que se quite no
 * rompa lo guardado (cae a Carta).
 */
enum class EstiloMix(val clave: String, val nombre: String, val corto: String) {
    CARTA("carta", "Carta", "Como la tarjeta del Inicio"),
    MOSAICO("mosaico", "Mosaico vivo", "Portadas que se van cambiando"),
    AIRE("aire", "Al aire", "Como una estación de radio"),
    DESFILE("desfile", "Desfile", "Portadas que pasan despacio"),
    CARTEL("cartel", "Cartel", "El nombre en grande"),
    // Hermanos de los Inicios y reproductores del mismo nombre. Los dibuja EscenasDeMix.kt.
    SANGRE("sangre", "A sangre", "La foto llega a las orillas y su color pinta todo"),
    FOTO("foto", "Foto completa", "Deslizas y pasas al siguiente mix"),
    PASILLO("pasillo", "Pasillo", "Sus canciones en fila, con su reflejo"),
    GALERIA("galeria", "Galería", "Sus portadas colgadas en una pared"),
    LISTA("lista", "Con la lista", "Las canciones empiezan casi desde arriba"),
    MURO("muro", "Muro", "El mix entero pegado, sin lista"),
    ;

    /** Uno de los que llenan la pantalla con su portada. */
    val enEscena: Boolean get() = ordinal >= SANGRE.ordinal

    companion object {
        fun de(clave: String?): EstiloMix = entries.firstOrNull { it.clave == clave } ?: CARTA
    }
}

/** Cómo salen los mixes en el Inicio de Foster, antes de abrirlos. Sin escoger, los de cada Inicio. */
enum class EstiloMixFuera(val clave: String, val nombre: String, val corto: String) {
    INICIO("inicio", "Los de tu Inicio", "Cada Inicio trae los suyos"),
    ORILLA("orilla", "De orilla a orilla", "Uno a la vez, a todo lo ancho"),
    BARAJA("baraja", "Baraja", "Avientas uno y sale el que sigue"),
    FRANJAS("franjas", "Franjas", "Cinco portadas en cada tarjeta"),
    PORTADA("portada", "En portada", "El de esta hora en grande"),
    REPISAS("repisas", "Repisas", "Tocas una canción y suena desde ahí"),
    ARTISTAS("artistas", "Quién sale", "Las caras de los que trae"),
    ;

    companion object {
        fun de(clave: String?): EstiloMixFuera = entries.firstOrNull { it.clave == clave } ?: INICIO
    }
}

object AparienciaMix {
    private const val PREFS = "apariencia"
    private const val CLAVE = "mix_dentro"
    private const val CLAVE_FUERA = "mix_fuera"

    /** Estado de Compose: al cambiarlo en Ajustes, un mix abierto cambia al momento. */
    var estilo by mutableStateOf(EstiloMix.CARTA)
        private set
    var fuera by mutableStateOf(EstiloMixFuera.INICIO)
        private set

    fun cargar(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        estilo = EstiloMix.de(p.getString(CLAVE, null))
        fuera = EstiloMixFuera.de(p.getString(CLAVE_FUERA, null))
    }

    fun elegir(context: Context, e: EstiloMix) {
        estilo = e
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLAVE, e.clave).apply()
    }

    fun elegirFuera(context: Context, e: EstiloMixFuera) {
        fuera = e
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLAVE_FUERA, e.clave).apply()
    }
}

/** Lo que dice "¿Por qué este mix?": de dónde salió, sus artistas, cuántas son tuyas y cuántas nuevas, y cuándo cambia. */
data class PorQueMix(
    val razon: String,
    /** Hasta 3 artistas principales con una canción suya (para su cara si no hay foto). */
    val artistas: List<Pair<String, Song>>,
    val tuyas: Int,
    val nuevas: Int,
    val minutos: Int,
    val cambia: String,
)

/**
 * [nuevas] = las del mix que nunca has escuchado. La razón sale de qué mix es (su id); los de otro origen usan su
 * descripción. "Cambia" dice la verdad de cada uno: el de tu hora se rehace al cambiar la parte del día, los demás
 * traen otras canciones al día siguiente.
 */
fun porQueDelMix(m: Mix, nuevas: Set<Long>, ahora: Long = System.currentTimeMillis()): PorQueMix {
    val franja = franjaDe(ahora)
    val razon = when {
        m.id == "lotuyo" -> "Tus favoritas y lo que más le pones. Cada día entra otra parte de ellas."
        m.id == "hora" -> "Lo que más suena ${franja.nombre}. Lo armo con lo que sueles escuchar a esta hora."
        m.id == "semana" -> "Lo que más ha sonado en los últimos 7 días."
        m.id.startsWith("artista:") -> m.id.removePrefix("artista:").let { "$it es de lo que más escuchas. Aquí va lo que tienes y lo que has oído de su música." }
        m.id == "internet" -> "Lo que has escuchado por internet sin descargarlo."
        m.id == "nuevas" -> "Lo que entró a tu celular en los últimos 30 días."
        m.id == "poco" -> "Canciones que tienes pero que casi no has puesto: 2 veces o menos."
        m.id == "rescate" -> "Las tienes en el celular pero hace mucho que no suenan. A ver si alguna vuelve."
        m.id == MIX_DESCUBRIR -> "Música que aún no tienes, sacada de las radios de lo que más escuchas."
        else -> m.descripcion
    }
    val artistas = m.canciones.groupBy { artistaPrincipal(it.artist) }
        .filterKeys { it.isNotBlank() }
        .entries.sortedByDescending { it.value.size }
        .take(3).map { it.key to it.value.first() }
    val cuantasNuevas = m.canciones.count { it.id in nuevas }
    val cambia = if (m.id == "hora") {
        val siguiente = Franja.entries[(franja.ordinal + 1) % Franja.entries.size]
        "Cambia a las ${siguiente.horas.first}:00, cuando empieza ${siguienteNombre(siguiente)}. Si te gusta así, guárdalo."
    } else {
        "Mañana trae otras canciones. Si te gusta así, guárdalo."
    }
    return PorQueMix(
        razon = razon,
        artistas = artistas,
        tuyas = m.canciones.size - cuantasNuevas,
        nuevas = cuantasNuevas,
        minutos = (m.canciones.sumOf { it.durationMs } / 60_000).toInt(),
        cambia = cambia,
    )
}

private fun siguienteNombre(f: Franja) = when (f) {
    Franja.MADRUGADA -> "la madrugada"
    Franja.MANANA -> "la mañana"
    Franja.TARDE -> "la tarde"
    Franja.NOCHE -> "la noche"
}

/**
 * Las canciones del mix que nunca has escuchado (ni 30 s): se marcan "NUEVA" en la lista. Se compara por título y
 * artista principal, para que la misma canción oída por internet y luego bajada no salga como nueva.
 */
fun nuevasDelMix(m: Mix, registro: List<Escucha>): Set<Long> {
    val oidas = registro.filter { it.completa || it.escuchadoMs >= 30_000 }
        .map { normalTexto(it.titulo) + "|" + normalTexto(artistaPrincipal(it.artista)) }.toSet()
    return m.canciones.filter { normalTexto(it.title) + "|" + normalTexto(artistaPrincipal(it.artist)) !in oidas }
        .map { it.id }.toSet()
}

/** Para la cabeza del Cartel: "Dom 20 dic". */
fun fechaCorta(ahora: Long = System.currentTimeMillis()): String {
    val c = Calendar.getInstance().apply { timeInMillis = ahora }
    val dias = listOf("Dom", "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb")
    val meses = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    return "${dias[c.get(Calendar.DAY_OF_WEEK) - 1]} ${c.get(Calendar.DAY_OF_MONTH)} ${meses[c.get(Calendar.MONTH)]}"
}
