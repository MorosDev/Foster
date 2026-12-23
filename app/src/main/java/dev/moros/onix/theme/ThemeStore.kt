package dev.moros.onix.theme

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Almacén de ajustes compartido por toda la app. */
internal val Context.ajustes by preferencesDataStore(name = "ajustes")

private inline fun <reified T : Enum<T>> Preferences.enumDe(key: Preferences.Key<String>): T? =
    this[key]?.let { v -> runCatching { enumValueOf<T>(v) }.getOrNull() }

/** Guarda qué tema está activo y los ajustes propios del usuario encima de él. */
class ThemeStore(private val context: Context) {
    private val temaActivo = stringPreferencesKey("tema_activo")
    private val fuenteEncabezado = stringPreferencesKey("fuente_encabezado")
    private val marcoPortada = stringPreferencesKey("marco_portada")
    private val tamanoPortada = stringPreferencesKey("tamano_portada_2")  // "_2": con los tamaños nuevos todos empiezan en Mediana
    private val miniGirar = booleanPreferencesKey("mini_girar")
    private val miniVuelta = stringPreferencesKey("mini_vuelta")
    private val miniRelleno = stringPreferencesKey("mini_relleno")
    private val disenoReproductor = stringPreferencesKey("diseno_reproductor_2")  // "_2": todos empiezan en Inmersivo
    private val fondoPortada = booleanPreferencesKey("fondo_portada")

    private val espejo = context.applicationContext.getSharedPreferences("apariencia", Context.MODE_PRIVATE)

    /**
     * El último tema que se vio, leído al instante. [activeTheme] tarda un momento en llegar y la primera pantalla salía
     * un instante en oscuro aunque el tema fuera claro.
     */
    val inicial: OnixTheme get() = BuiltInThemes.byId(espejo.getString("tema_visto", null))

    fun recordar(id: String) {
        if (espejo.getString("tema_visto", null) != id) espejo.edit().putString("tema_visto", id).apply()
    }

    /** El tema elegido, con los ajustes propios del usuario encima. */
    val activeTheme: Flow<OnixTheme> =
        context.ajustes.data.map { prefs ->
            val base = BuiltInThemes.byId(prefs[temaActivo])
            val encabezado = prefs.enumDe<FontChoice>(fuenteEncabezado)
            val marco = prefs.enumDe<CoverFrame>(marcoPortada)
            val tamano = prefs.enumDe<CoverSize>(tamanoPortada)
            base.copy(
                type = if (encabezado == null) base.type else base.type.copy(headingFont = encabezado),
                shape = base.shape.copy(
                    coverFrame = marco ?: base.shape.coverFrame,
                    coverSize = tamano ?: base.shape.coverSize,
                ),
                mini = MiniStyle(
                    girar = prefs[miniGirar] ?: base.mini.girar,
                    vuelta = prefs.enumDe<VueltaDisco>(miniVuelta) ?: base.mini.vuelta,
                    relleno = prefs.enumDe<RellenoMini>(miniRelleno) ?: base.mini.relleno,
                ),
                reproductor = ReproductorStyle(
                    diseno = prefs.enumDe<DisenoReproductor>(disenoReproductor) ?: base.reproductor.diseno,
                    fondo = prefs[fondoPortada] ?: base.reproductor.fondo,
                ),
            )
        }

    suspend fun setCoverFrame(frame: CoverFrame) {
        context.ajustes.edit { it[marcoPortada] = frame.name }
    }

    suspend fun setCoverSize(size: CoverSize) {
        context.ajustes.edit { it[tamanoPortada] = size.name }
    }

    suspend fun setHeadingFont(font: FontChoice) {
        context.ajustes.edit { it[fuenteEncabezado] = font.name }
    }

    suspend fun setMiniGirar(valor: Boolean) {
        context.ajustes.edit { it[miniGirar] = valor }
    }

    suspend fun setMiniVuelta(valor: VueltaDisco) {
        context.ajustes.edit { it[miniVuelta] = valor.name }
    }

    suspend fun setMiniRelleno(valor: RellenoMini) {
        context.ajustes.edit { it[miniRelleno] = valor.name }
    }

    suspend fun setDisenoReproductor(valor: DisenoReproductor) {
        context.ajustes.edit { it[disenoReproductor] = valor.name }
    }

    suspend fun setFondoPortada(valor: Boolean) {
        context.ajustes.edit { it[fondoPortada] = valor }
    }

    suspend fun select(id: String) {
        context.ajustes.edit { it[temaActivo] = id }
    }
}
