package dev.moros.onix.ui

import dev.moros.onix.theme.tarjeta
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Actualizaciones
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Una pieza de terceros y el archivo (en assets/licencias) con el texto de su licencia. */
private class PiezaLicencia(val nombre: String, val licencia: String, val archivo: String) {
    /** Cómo viaja en la pila de páginas de Ajustes. */
    val clave get() = "$archivo|$nombre|$licencia"
}

/** Lo mismo que AVISOS-DE-TERCEROS.md (en la raíz del código). Si cambia una dependencia, cambiar los dos. */
private val BIBLIOTECAS = listOf(
    PiezaLicencia("NewPipe Extractor", "GPL-3.0", "GPL-3.0.txt"),
    PiezaLicencia("youtubedl-android", "GPL-3.0", "GPL-3.0.txt"),
    PiezaLicencia("yt-dlp", "Unlicense", "Unlicense.txt"),
    PiezaLicencia("Python", "PSF-2.0", "PSF-2.0.txt"),
    PiezaLicencia("FFmpeg", "LGPL-2.1", "LGPL-2.1.txt"),
    PiezaLicencia("AndroidX Media3", "Apache-2.0", "Apache-2.0.txt"),
    PiezaLicencia("Jetpack Compose y AndroidX", "Apache-2.0", "Apache-2.0.txt"),
    PiezaLicencia("Kotlin y kotlinx.serialization", "Apache-2.0", "Apache-2.0.txt"),
    PiezaLicencia("Guava, Jackson y Apache Commons", "Apache-2.0", "Apache-2.0.txt"),
    PiezaLicencia("LiteRT", "Apache-2.0", "Apache-2.0.txt"),
    PiezaLicencia("U²-Net", "Apache-2.0", "Apache-2.0.txt"),
    PiezaLicencia("MediaPipe", "Apache-2.0", "Apache-2.0.txt"),
    PiezaLicencia("PP-OCR (PaddlePaddle)", "Apache-2.0", "Apache-2.0.txt"),
    PiezaLicencia("desugar_jdk_libs", "GPL-2.0 con Classpath Exception", "GPL-2.0-con-Classpath-Exception.txt"),
)

private val TIPOGRAFIAS = listOf(
    "Inter", "Manrope", "Sora", "Cormorant Garamond", "Unbounded", "IM FELL English", "Marcellus", "UnifrakturMaguntia",
    "Bricolage Grotesque", "Figtree", "Geist", "Onest", "Rethink Sans", "Schibsted Grotesk", "Familjen Grotesk",
    "Plus Jakarta Sans", "DM Sans", "Hanken Grotesk", "Space Grotesk", "Outfit", "Syne", "Fraunces", "Instrument Serif", "Archivo",
    "Gochi Hand",
).map { PiezaLicencia(it, "OFL-1.1", "OFL-1.1.txt") }

private val FOSTER = PiezaLicencia("Foster", "GPL-3.0", "GPL-3.0.txt")

/**
 * Ajustes → Licencias: Foster es software libre (GPLv3) y aquí se ve quién hizo cada pieza que usa, con el texto completo
 * de cada licencia (la GPL pide que viaje con la app). [onAbrir] recibe la clave de la pieza para [TextoLicencia].
 */
@Composable
internal fun Licencias(onBack: () -> Unit, onAbrir: (String) -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val context = LocalContext.current
    PaginaAjuste("Licencias", onAtras = onBack) {
        Caja {
            OnixText("Foster es software libre", size = o.text(15), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            NotaA("Licencia GPLv3: cualquiera puede ver el código, cambiarlo y compartirlo, siempre que lo comparta igual de libre. Aquí está quién hizo cada pieza que usa.")
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonCaja("Ver el código", blanco = true, modifier = Modifier.weight(1f)) {
                    runCatching {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://github.com/" + Actualizaciones.REPO)))
                    }
                }
                BotonCaja("Licencia de Foster", blanco = false, modifier = Modifier.weight(1f)) { onAbrir(FOSTER.clave) }
            }
        }
        Sec("Bibliotecas")
        Grupo {
            BIBLIOTECAS.forEachIndexed { i, p ->
                if (i > 0) Separador()
                Renglon(IconosAjustes.codigo, p.nombre, p.licencia, onClick = { onAbrir(p.clave) })
            }
        }
        Sec("Tipografías")
        Grupo {
            TIPOGRAFIAS.forEachIndexed { i, p ->
                if (i > 0) Separador()
                Renglon(IconosAjustes.letra, p.nombre, p.licencia, onClick = { onAbrir(p.clave) })
            }
        }
        Sec("Datos")
        Grupo {
            Renglon(IconosAjustes.datos, "MusicBrainz", "Géneros y etiquetas · CC BY-NC-SA 3.0", onClick = {
                runCatching {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://creativecommons.org/licenses/by-nc-sa/3.0/")))
                }
            })
            Separador()
            Renglon(IconosAjustes.datos, "LRCLIB", "Letras", onClick = null)
            Separador()
            Renglon(IconosAjustes.datos, "Radio Browser", "Directorio de radios", onClick = null)
            Separador()
            Renglon(IconosAjustes.datos, "Apple Music · Shazam", "Top México (nombres y orden)", onClick = null)
        }
        OnixText("Foster no está afiliado a YouTube, Google, Apple ni Shazam.", size = o.text(12), color = e.tenue, align = TextAlign.Start,
            maxLines = 2, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
    }
}

@Composable
private fun BotonCaja(texto: String, blanco: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val e = Onix.inicio
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(if (blanco) e.texto else e.linea).clickableSinOnda(onClick),
        contentAlignment = Alignment.Center,
    ) {
        OnixText(texto, size = Onix.current.text(13), color = if (blanco) e.fondo else e.texto, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** El texto completo de una licencia. [clave] = "archivo|nombre|licencia" (ver [PiezaLicencia.clave]). */
@Composable
internal fun TextoLicencia(clave: String, onBack: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    val context = LocalContext.current
    val partes = clave.split('|')
    val archivo = partes.getOrNull(0).orEmpty()
    val nombre = partes.getOrNull(1).orEmpty()
    val licencia = partes.getOrNull(2).orEmpty()
    val texto by produceState<String?>(null, archivo) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("licencias/$archivo").bufferedReader().use { it.readText() } }.getOrNull()
        }
    }
    PaginaAjuste(nombre, onAtras = onBack) {
        OnixText("$licencia · texto completo", size = o.text(14), color = e.tenue, align = TextAlign.Start,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).tarjeta(RoundedCornerShape(16.dp)).padding(16.dp)) {
            androidx.compose.material3.Text(
                texto ?: "",
                style = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 16.sp, color = e.tenue),
            )
        }
    }
}
