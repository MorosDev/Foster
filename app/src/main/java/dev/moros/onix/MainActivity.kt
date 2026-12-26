package dev.moros.onix

import android.graphics.Color
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.mutableStateOf
import dev.moros.onix.ui.extraerLink
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import dev.moros.onix.data.LibraryPrefs
import dev.moros.onix.playback.OnixPlayer
import dev.moros.onix.theme.OnixThemeProvider
import dev.moros.onix.theme.ThemeStore
import dev.moros.onix.ui.OnixApp
import dev.moros.onix.ui.Sesion

class MainActivity : ComponentActivity() {

    private lateinit var player: OnixPlayer

    /** Link compartido desde otra app (YouTube, navegador…) para el descargador. */
    private val linkEntrante = mutableStateOf<String?>(null)

    /** Atajo del ícono (mantener presionado el ícono de Foster). */
    private val atajo = mutableStateOf<String?>(null)

    /** Link de Foster (canción compartida) que se tocó. */
    private val cancionCompartida = mutableStateOf<android.net.Uri?>(null)

    private fun leerLink(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW && intent.data?.host in dev.moros.onix.data.Compartir.DOMINIOS) {
            cancionCompartida.value = intent.data
        }
        intent?.action?.takeIf {
            it in setOf(dev.moros.onix.ui.ATAJO_ALEATORIO, dev.moros.onix.ui.ATAJO_FAVORITAS, dev.moros.onix.ui.ATAJO_CONTINUAR, dev.moros.onix.ui.ATAJO_BUSCAR)
        }?.let { atajo.value = it }
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            extraerLink(intent.getStringExtra(Intent.EXTRA_TEXT))?.let { linkEntrante.value = it }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        leerLink(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        dev.moros.onix.data.Rendimiento.iniciar(applicationContext)
        dev.moros.onix.playback.EstadoAutomix.iniciar(applicationContext)
        // Después de Rendimiento: el modo ligero usa su "celular modesto".
        dev.moros.onix.data.ModoLigero.iniciar(applicationContext)
        dev.moros.onix.data.BrillosElegidos.iniciar(applicationContext)
        dev.moros.onix.data.HechasAMano.iniciar(applicationContext)
        dev.moros.onix.data.ArtistasPerdidos.cargar(applicationContext)
        // Las que ya están se leen enseguida; preguntar por nuevas espera a que la app termine de abrir.
        lifecycleScope.launch {
            dev.moros.onix.data.HechasAMano.cargar(applicationContext)
            kotlinx.coroutines.delay(20_000)
            dev.moros.onix.data.HechasAMano.buscarNuevas(applicationContext)
            dev.moros.onix.data.ArtistasPerdidos.buscar(applicationContext)
        }
        dev.moros.onix.data.RecorteEnLetra.iniciar(applicationContext)
        // Ajustes también lo lee, y se puede llegar ahí sin haber abierto el reproductor.
        dev.moros.onix.ui.LetraReproductor.cargar(applicationContext)
        // Antes de dibujar nada: si no, la primera pantalla sale un instante con la letra predeterminada.
        dev.moros.onix.theme.LetraFoster.iniciar(applicationContext)
        dev.moros.onix.theme.DisenoElegido.iniciar(applicationContext)
        dev.moros.onix.theme.BarraElegida.iniciar(applicationContext)
        dev.moros.onix.theme.ReproductorElegido.iniciar(applicationContext)
        dev.moros.onix.theme.AccesosRapidos.iniciar(applicationContext)
        dev.moros.onix.theme.InicioElegido.iniciar(applicationContext)
        // Solo en Lab: cuenta los cuadros trabados por pantalla (Ayuda → Diagnóstico).
        if (BuildConfig.LAB) dev.moros.onix.data.Cuadros.escuchar(this)
        dev.moros.onix.data.ImagenRemota.iniciar(applicationContext)
        // Antes de dibujar: si no, una canción de internet con portada propia sale un instante con la de siempre.
        dev.moros.onix.data.Metadatos.cargar(applicationContext)
        dev.moros.onix.data.EstadoFuentes.iniciar(applicationContext)
        dev.moros.onix.data.Fallos.instalar(applicationContext, dev.moros.onix.ui.VERSION_ONIX)
        // Avisos de fallos: si Foster se cerró solo hace poco, lo dice al abrir.
        dev.moros.onix.data.Avisos.revisarCierre(applicationContext)
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.Default) { dev.moros.onix.grimorio.granoDePapel() }
        // Si la persona lo prendió, el reporte del cierre se manda solo (si no hay red, a la siguiente vez).
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) { dev.moros.onix.data.Reportes.mandarCierreSiToca(applicationContext) }
        // El Grimorio arma su página cada mañana a las 5:00, aunque no abras Foster.
        dev.moros.onix.grimorio.GrimorioWorker.programar(applicationContext)
        dev.moros.onix.playback.ModoGrimorio.iniciar(applicationContext)

        val themes = ThemeStore(applicationContext)
        val prefs = LibraryPrefs(applicationContext)
        player = OnixPlayer(applicationContext)
        leerLink(intent)

        setContent {
            val theme by themes.activeTheme.collectAsState(initial = themes.inicial)
            // El que escogió la persona se queda como está ([theme]); un diseño que trae sus propios colores va encima.
            val visto = if (dev.moros.onix.theme.DisenoElegido.diseno == dev.moros.onix.theme.Diseno.DISCO) dev.moros.onix.ui.rememberTemaDisco(player) else theme

            // Íconos de la barra de estado claros u oscuros según el tema.
            LaunchedEffect(theme.id) { themes.recordar(theme.id) }
            LaunchedEffect(visto.dark) {
                val style = if (visto.dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                dev.moros.onix.theme.BarrasDelSistema.alCambiarDeTema(window, claro = !visto.dark)
            }

            // Animación de arranque solo la primera vez que se abre (encima de la app, que ya va cargando debajo).
            // Si Android está restaurando la app donde la dejaste (la cerró en segundo plano), no hay arranque:
            // estabas en medio de algo y la animación saldría encima de otra pantalla.
            var arranque by remember { mutableStateOf(!dev.moros.onix.ui.Arranque.visto && savedInstanceState == null) }
            androidx.compose.foundation.layout.Box {
                dev.moros.onix.ui.FundidoDeTema(visto, window) { puesto ->
                    OnixThemeProvider(puesto) {
                        OnixApp(
                            theme = theme,
                            player = player,
                            prefs = prefs,
                            themes = themes,
                            linkEntrante = linkEntrante.value,
                            onLinkUsado = { linkEntrante.value = null },
                            atajo = atajo.value,
                            cancionCompartida = cancionCompartida.value,
                            onCancionCompartidaUsada = { cancionCompartida.value = null },
                            onAtajoUsado = { atajo.value = null },
                        )
                    }
                }
                if (arranque) dev.moros.onix.ui.ArranqueOnix(onTerminar = { arranque = false })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Sesion.alVolver()
        player.connect(lifecycleScope)
    }

    override fun onStop() {
        Sesion.alSalir()
        player.release()
        super.onStop()
    }

    override fun onDestroy() {
        // Cerrar la app (quitarla de recientes) empieza una sesión nueva.
        if (isFinishing) Sesion.reiniciar()
        super.onDestroy()
    }
}
