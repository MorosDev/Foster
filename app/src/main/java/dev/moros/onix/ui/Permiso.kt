package dev.moros.onix.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.R
import dev.moros.onix.theme.BIENVENIDA
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** El aviso del permiso sale una vez por sesión (si lo cierras, no vuelve hasta la próxima vez que abras Foster). */
object AvisoPermisoSesion {
    var cerrado = false
}

/**
 * Notificación dentro de la app (diseño de la bienvenida): 1.4 s después de entrar baja rebotando con el ícono de
 * Foster. Al tocarla sale el aviso de Android; con ✕ se cierra.
 */
@Composable
fun AvisoPermiso(onTocar: () -> Unit, onCerrar: () -> Unit, modifier: Modifier = Modifier) {
    val e = BIENVENIDA
    val o = Onix.current
    val baja = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        delay(1400)
        baja.animateTo(1f, tween(700, easing = CubicBezierEasing(0.3f, 1.5f, 0.5f, 1f)))
    }
    fun irse(despues: () -> Unit) {
        scope.launch {
            baja.animateTo(0f, tween(300, easing = CubicBezierEasing(0.42f, 0f, 1f, 1f)))
            despues()
        }
    }
    val forma = RoundedCornerShape(18.dp)
    Box(
        modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 8.dp, vertical = 8.dp)
            .graphicsLayer {
                translationY = -(size.height + 64.dp.toPx()) * (1f - baja.value)
                alpha = if (baja.value <= 0f) 0f else 1f
            },
    ) {
        Row(
            Modifier.fillMaxWidth().shadow(16.dp, forma).clip(forma)
                .background(e.aviso.copy(alpha = 0.95f)).border(1.dp, e.avisoLinea, forma)
                .clickableSinOnda { irse(onTocar) }
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(40.dp).graphicsLayer { scaleX = 1.5f; scaleY = 1.5f })
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                OnixText("Foster · ahora", size = o.text(11), color = e.tenue, align = TextAlign.Start)
                OnixText("Escucha sin conexión", size = o.text(14), color = e.tinta, weight = FontWeight.Bold, align = TextAlign.Start)
                OnixText(
                    "Dame permiso para ver tu música y podrás descargar y escuchar donde sea.",
                    size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 2,
                )
            }
            Box(Modifier.size(40.dp).clickableSinOnda { irse(onCerrar) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, "Cerrar", tint = e.tenue, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Antes de pedir el permiso para descargar: para qué es. "Dar permiso" abre el aviso de Android. */
@Composable
fun HojaPermiso(onDar: () -> Unit, onAhoraNo: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    OnixSheet(onAhoraNo) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            OnixText("Para descargar necesito un permiso", size = o.text(20), color = p.textPrimary, weight = FontWeight.ExtraBold, align = TextAlign.Start, maxLines = 2)
            Spacer(Modifier.height(8.dp))
            OnixText(
                "Así guardo las canciones en tu celular y las escuchas aunque no tengas internet. Solo veo tu música, nada más.",
                size = o.text(14), color = p.textSecondary, align = TextAlign.Start, maxLines = 4,
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotonPermiso("Dar permiso", principal = true, modifier = Modifier.weight(1f), onClick = onDar)
                BotonPermiso("Ahora no", principal = false, modifier = Modifier.weight(1f), onClick = onAhoraNo)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** En Biblioteca, mientras no hay permiso: explica y deja darlo. */
@Composable
fun TarjetaSinPermiso(onDar: () -> Unit, modifier: Modifier = Modifier) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(16.dp)
    Column(modifier.fillMaxWidth().clip(forma).border(1.dp, p.borderStrong, forma).padding(16.dp)) {
        OnixText(
            "Todavía no veo tu música. Puedes escuchar todo con internet; para lo que ya tienes descargado y escuchar sin conexión, necesito un permiso.",
            size = o.text(14), color = p.textSecondary, align = TextAlign.Start, maxLines = 5,
        )
        Spacer(Modifier.height(16.dp))
        BotonPermiso("Dar permiso", principal = false, onClick = onDar)
    }
}

@Composable
internal fun BotonPermiso(texto: String, principal: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val rojo = BIENVENIDA.rojo
    Box(
        modifier.height(48.dp).clip(CircleShape)
            .then(if (principal) Modifier.background(rojo) else Modifier.border(1.dp, rojo, CircleShape))
            .tocableHundido(onClick, 0.96f)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        OnixText(texto, size = o.text(14), color = if (principal) Color.White else p.textPrimary, weight = FontWeight.Bold)
    }
}
