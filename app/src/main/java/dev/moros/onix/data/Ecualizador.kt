package dev.moros.onix.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.ln
import dev.moros.onix.playback.CurvaPro
import dev.moros.onix.playback.BandaPro
import dev.moros.onix.playback.Compresor
import dev.moros.onix.playback.Nocturno

/**
 * El servicio aplica estos ajustes en Android o en el motor propio de Foster.
 * Los presets se definen como una curva en 5 frecuencias de referencia y se adaptan a las bandas que tenga
 * el celular (casi siempre 5, a veces más). Lo que mueves a mano queda como "Tuyo".
 */
@Serializable
data class PresetEq(val nombre: String, /** dB en [Ecualizador.REFERENCIA]. */ val curva: List<Float>)

@Serializable
data class PerfilFoster(
    val nombre: String,
    val curva: CurvaPro,
    val previoDb: Float,
    val amplitud: Float,
    val graves: Float,
    val balance: Float,
    val compensar: Boolean,
    val bajito: Boolean? = null,
    val cruce: Boolean? = null,
    val compresor: Compresor? = null,
)

@Serializable
data class AjustesEq(
    val activo: Boolean = false,
    /** Nombre del preset elegido ("Tuyo" = la curva a mano). */
    val preset: String = "Normal",
    /** La curva "Tuya", en dB, una por banda del celular. */
    val tuyo: List<Float> = emptyList(),
    /** Refuerzo de graves, 0 a 1. */
    val graves: Float = 0f,
    /** Balance: -1 = todo a la izquierda, 0 = centro, 1 = todo a la derecha. */
    val balance: Float = 0f,
    /** Presets que guardaste. */
    val propios: List<PresetEq> = emptyList(),
    val foster: Boolean = false,
    val tuyoFoster: List<Float> = emptyList(),
    val previoDb: Float = 0f,
    val amplitud: Float = 1f,
    val avanzada: CurvaPro? = null,
    val compensar: Boolean = true,
    val perfiles: List<PerfilFoster> = emptyList(),
    /** Acerca cada canción al mismo volumen. Funciona con cualquier motor, incluso con el ecualizador apagado. */
    val volumenParejo: Boolean = true,
    val objetivoLufs: Int = -14,
    val picoReal: Boolean = false,
    /** Con el volumen del celular bajo, realza graves y agudos que el oído deja de percibir. */
    val bajito: Boolean = true,
    /** Con audífonos, pasa un poco de los graves de cada lado al otro, como al oír bocinas. */
    val cruce: Boolean = false,
    val compresor: Compresor = Compresor(),
    /** Modo nocturno, 0 a 3 (ver [Nocturno]). No va en los perfiles: cambiar de audífonos no debe prenderlo ni quitarlo. */
    val nocturno: Int = 0,
    /** Salida (clave de [dev.moros.onix.playback.SalidaAudio]) → nombre del perfil que se pone solo. */
    val porSalida: Map<String, String> = emptyMap(),
    /** Solo se guardan las correcciones manuales. Sin entrada se usa la detección de Android. */
    val tipoPorSalida: Map<String, String> = emptyMap(),
    @kotlinx.serialization.Transient val salidaTemporal: String? = null,
    /** Lo que tenías antes de que una salida pusiera su perfil; regresa al volver a una salida sin perfil. */
    val respaldoSalida: RespaldoSalida? = null,
) {
    internal val modoNocturno: Nocturno get() = Nocturno.de(nocturno)

    /** Al guardar o desconectar se descartan tanto la asignación temporal como el sonido que aplicó. */
    fun sinSalidaTemporal(): AjustesEq {
        val clave = salidaTemporal ?: return this
        val base = respaldoSalida?.let { restaurar(it) } ?: this
        return base.copy(porSalida = porSalida - clave, tipoPorSalida = tipoPorSalida - clave, salidaTemporal = null)
    }

    fun curvaFoster(): CurvaPro = avanzada ?: CurvaPro(5,
        Ecualizador.nivelesActuales(copy(foster = true), Ecualizador.FOSTER).mapIndexed { i, db ->
            BandaPro(Ecualizador.REFERENCIA[i], db, 0.85f)
        })

    fun conCurva(c: CurvaPro): AjustesEq = if (c.modo == 5)
        copy(avanzada = null, preset = Ecualizador.TUYO, tuyoFoster = c.puntos.map { it.db })
    else copy(avanzada = c)

    fun perfil(nombre: String) = PerfilFoster(nombre, curvaFoster(), previoDb, amplitud, graves, balance, compensar, bajito, cruce, compresor)

    fun aplicar(p: PerfilFoster): AjustesEq = conCurva(p.curva).copy(
        foster = true, activo = true, previoDb = p.previoDb, amplitud = p.amplitud,
        graves = p.graves, balance = p.balance, compensar = p.compensar,
        bajito = p.bajito ?: bajito, cruce = p.cruce ?: cruce,
        // Un perfil de antes del compresor se guardó sin él: aplicarlo lo apaga.
        compresor = p.compresor ?: compresor.copy(activo = false),
    )

    fun respaldo() = RespaldoSalida(perfil("respaldo"), activo, foster, preset, tuyo, tuyoFoster, avanzada)

    fun restaurar(r: RespaldoSalida): AjustesEq {
        val base = aplicar(r.perfil)
        return base.copy(
            activo = r.activo, foster = r.foster, preset = r.preset,
            tuyo = r.tuyo ?: tuyo,
            // Los respaldos antiguos solo guardaban la curva audible.
            tuyoFoster = r.tuyoFoster ?: if (r.preset == Ecualizador.TUYO) base.tuyoFoster else tuyoFoster,
            avanzada = if (r.tuyoFoster == null) base.avanzada else r.avanzada,
            respaldoSalida = null,
        )
    }
}

@Serializable
data class RespaldoSalida(
    val perfil: PerfilFoster, val activo: Boolean, val foster: Boolean, val preset: String,
    val tuyo: List<Float>? = null, val tuyoFoster: List<Float>? = null, val avanzada: CurvaPro? = null,
)


/** Las bandas del ecualizador del celular (las publica el servicio al crearlo). */
data class BandasEq(val frecuenciasHz: List<Int>, val minDb: Float, val maxDb: Float) {
    companion object {
        /** Mientras el servicio no las da: las 5 de casi todos los celulares. */
        val COMUNES = BandasEq(listOf(60, 230, 910, 3600, 14000), -15f, 15f)
    }
}

object Ecualizador {
    const val TUYO = "Tuyo"
    val REFERENCIA = dev.moros.onix.playback.CurvaFoster.frecuencias
    val FOSTER = BandasEq(REFERENCIA, -12f, 12f)
    val PRESETS = listOf(
        PresetEq("Normal", listOf(0f, 0f, 0f, 0f, 0f)),
        PresetEq("Graves", listOf(6f, 4f, 0f, 0f, 0f)),
        PresetEq("Voces", listOf(-2f, -1f, 3f, 4f, 1f)),
        PresetEq("Agudos", listOf(0f, 0f, 0f, 3f, 6f)),
        PresetEq("Sonoro", listOf(4f, 2f, -1f, 2f, 4f)),
        // Para la noche: menos retumbo y menos brillo, más suave al oído.
        PresetEq("Noche", listOf(-3f, -1f, 1f, 0f, -4f)),
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val _ajustes = MutableStateFlow(AjustesEq())
    val ajustes: StateFlow<AjustesEq> = _ajustes.asStateFlow()
    private val _bandas = MutableStateFlow(BandasEq.COMUNES)
    val bandas: StateFlow<BandasEq> = _bandas.asStateFlow()
    @Volatile private var leido = false

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("ecualizador", Context.MODE_PRIVATE)

    fun cargar(context: Context) {
        if (leido) return
        leido = true
        prefs(context).getString("ajustes", null)?.let { t ->
            runCatching { json.decodeFromString(AjustesEq.serializer(), t) }.getOrNull()?.let { _ajustes.value = it }
        }
    }

    /** [guardar] = false mientras arrastras una barra (suena al momento; se guarda al soltar). */
    fun cambiar(context: Context, guardar: Boolean = true, cambio: (AjustesEq) -> AjustesEq) {
        cargar(context)
        val nuevo = cambio(_ajustes.value)
        _ajustes.value = nuevo
        if (guardar) prefs(context).edit().putString("ajustes", json.encodeToString(AjustesEq.serializer(), nuevo.sinSalidaTemporal())).apply()
    }

    fun publicarBandas(b: BandasEq) { _bandas.value = b }

    /** La curva de un preset en las bandas del celular (interpolada en escala logarítmica de frecuencia). */
    fun curvaEn(preset: PresetEq, bandas: BandasEq): List<Float> = bandas.frecuenciasHz.map { f -> interpolar(preset.curva, f) }

    private fun interpolar(curva: List<Float>, f: Int): Float {
        val x = ln(f.toDouble().coerceAtLeast(1.0))
        val xs = REFERENCIA.map { ln(it.toDouble()) }
        if (x <= xs.first()) return curva.first()
        if (x >= xs.last()) return curva.last()
        val i = xs.indexOfLast { it <= x }
        val t = ((x - xs[i]) / (xs[i + 1] - xs[i])).toFloat()
        return curva[i] + (curva[i + 1] - curva[i]) * t
    }

    /** Al cambiar de motor conserva la curva manual del otro, aunque tenga distintas bandas. */
    fun elegirMotor(a: AjustesEq, foster: Boolean, celular: BandasEq): AjustesEq {
        val nuevo = a.copy(foster = foster)
        if (a.preset != TUYO || a.foster == foster) return nuevo
        return when {
            foster && a.tuyoFoster.isEmpty() -> nuevo.copy(tuyoFoster = comoPreset(TUYO, a.tuyo, celular).curva)
            !foster && a.tuyo.isEmpty() && a.tuyoFoster.size == REFERENCIA.size ->
                nuevo.copy(tuyo = curvaEn(PresetEq(TUYO, a.tuyoFoster), celular))
            else -> nuevo
        }
    }

    /** Los dB de cada banda del motor seleccionado. */
    fun nivelesActuales(a: AjustesEq = _ajustes.value, b: BandasEq = if (a.foster) FOSTER else _bandas.value): List<Float> {
        val manual = if (a.foster) a.tuyoFoster else a.tuyo
        if (a.preset == TUYO && manual.size == b.frecuenciasHz.size) return manual.map { it.coerceIn(b.minDb, b.maxDb) }
        val p = (PRESETS + a.propios).firstOrNull { it.nombre == a.preset } ?: PRESETS.first()
        return curvaEn(p, b).map { it.coerceIn(b.minDb, b.maxDb) }
    }

    /** Para guardar la curva actual como preset propio (en las frecuencias de referencia). */
    fun comoPreset(nombre: String, niveles: List<Float>, b: BandasEq): PresetEq {
        val ref = REFERENCIA.map { f ->
            val i = b.frecuenciasHz.indices.minByOrNull { kotlin.math.abs(ln(b.frecuenciasHz[it].toDouble()) - ln(f.toDouble())) } ?: 0
            niveles.getOrElse(i) { 0f }
        }
        return PresetEq(nombre, ref)
    }

    /** "60", "230", "910", "3.6k", "14k". */
    fun etiqueta(hz: Int): String = when {
        hz >= 10_000 -> "${hz / 1000}k"
        hz >= 1_000 -> String.format(java.util.Locale.US, "%.1fk", hz / 1000f).replace(".0k", "k")
        else -> "$hz"
    }
}
