package dev.moros.onix.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Una pieza de terceros y el archivo (en assets/licencias) con el texto de su licencia. */
private class PiezaLicencia(val nombre: String, val licencia: String, val archivo: String)

private class GrupoLicencias(val titulo: String, val piezas: List<PiezaLicencia>)

/** Lo mismo que AVISOS-DE-TERCEROS.md (en la raíz del código). Si cambia una dependencia, cambiar los dos. */
private val GRUPOS = listOf(
    GrupoLicencias(
        "BIBLIOTECAS",
        listOf(
            PiezaLicencia("NewPipe Extractor", "GPL-3.0", "GPL-3.0.txt"),
            PiezaLicencia("youtubedl-android", "GPL-3.0", "GPL-3.0.txt"),
            PiezaLicencia("yt-dlp", "Unlicense", "Unlicense.txt"),
            PiezaLicencia("Python", "PSF-2.0", "PSF-2.0.txt"),
            PiezaLicencia("FFmpeg", "LGPL-2.1", "LGPL-2.1.txt"),
            PiezaLicencia("AndroidX Media3", "Apache-2.0", "Apache-2.0.txt"),
            PiezaLicencia("Jetpack Compose y AndroidX", "Apache-2.0", "Apache-2.0.txt"),
            PiezaLicencia("Kotlin y kotlinx.serialization", "Apache-2.0", "Apache-2.0.txt"),
            PiezaLicencia("Guava, Jackson y Apache Commons", "Apache-2.0", "Apache-2.0.txt"),
            PiezaLicencia("desugar_jdk_libs", "GPL-2.0 con Classpath Exception", "GPL-2.0-con-Classpath-Exception.txt"),
        ),
    ),
    GrupoLicencias(
        "TIPOGRAFÍAS",
        listOf(
            PiezaLicencia("Inter, Manrope, Sora, Cormorant Garamond, IM FELL English, Marcellus, UnifrakturMaguntia y GFS Didot", "OFL-1.1", "OFL-1.1.txt"),
        ),
    ),
)

/**
 * Ajustes → Licencias: Foster es software libre (GPLv3) y aquí se ve quién hizo cada pieza que usa, con el texto completo
 * de cada licencia (la GPL pide que viaje con la app). Mismo acomodo que "Problemas comunes".
 */
@Composable
internal fun Licencias(onBack: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    var abierta by remember { mutableStateOf<PiezaLicencia?>(null) }
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize().background(p.background).clickableSinOnda {}) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            EncabezadoLicencias("Licencias", onBack)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 32.dp),
            ) {
                Parrafo(
                    "Foster es software libre: puedes usarlo, estudiarlo, compartirlo y cambiarlo bajo la GNU General Public " +
                        "License v3. Si compartes una versión cambiada, también va con su código y con la misma licencia.",
                )
                FilaLicencia(PiezaLicencia("Foster", "GPL-3.0", "GPL-3.0.txt")) { abierta = it }
                GRUPOS.forEach { g ->
                    EtiquetaLicencias(g.titulo)
                    g.piezas.forEach { pieza -> FilaLicencia(pieza) { abierta = it } }
                }
                EtiquetaLicencias("DATOS")
                Parrafo(
                    "Géneros y etiquetas de MusicBrainz (CC BY-NC-SA 3.0), filtrados y normalizados por Foster. Letras de LRCLIB. " +
                        "Directorio de radios de Radio Browser. Top México de Apple Music (o de Shazam si no responde). " +
                        "Foster no está afiliado a YouTube, Google, Apple ni Shazam.",
                )
            }
        }
    }
    abierta?.let { TextoLicencia(it) { abierta = null } }
}

@Composable
private fun TextoLicencia(pieza: PiezaLicencia, onBack: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val texto by produceState<String?>(null, pieza.archivo) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("licencias/${pieza.archivo}").bufferedReader().use { it.readText() } }.getOrNull()
        }
    }
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize().background(p.background).clickableSinOnda {}) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            EncabezadoLicencias(pieza.licencia, onBack)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 32.dp),
            ) {
                OnixText(
                    texto ?: "",
                    size = o.text(12),
                    color = p.textSecondary,
                    align = TextAlign.Start,
                    numerosFijos = false,
                    maxLines = Int.MAX_VALUE,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun EncabezadoLicencias(titulo: String, onBack: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ControlSlot(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = p.textPrimary) }
        Spacer(Modifier.width(8.dp))
        OnixText(titulo, size = o.text(20), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start)
    }
}

@Composable
private fun Parrafo(texto: String) {
    val o = Onix.current
    OnixText(texto, size = o.text(13), color = o.palette.textSecondary, align = TextAlign.Start, numerosFijos = false,
        maxLines = Int.MAX_VALUE, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
}

@Composable
private fun EtiquetaLicencias(texto: String) {
    val o = Onix.current
    OnixText(texto, size = o.text(12), color = o.palette.textSecondary, weight = FontWeight.ExtraBold, letterSpacing = 1.sp,
        align = TextAlign.Start, numerosFijos = false, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp))
}

@Composable
private fun FilaLicencia(pieza: PiezaLicencia, onClick: (PiezaLicencia) -> Unit) {
    val o = Onix.current
    val p = o.palette
    Column(
        Modifier.fillMaxWidth().clickableSinOnda { onClick(pieza) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        OnixText(pieza.nombre, size = o.text(15), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start,
            numerosFijos = false, maxLines = 3, modifier = Modifier.fillMaxWidth())
        OnixText(pieza.licencia, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
    }
}
