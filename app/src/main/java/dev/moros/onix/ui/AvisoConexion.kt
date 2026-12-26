package dev.moros.onix.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.moros.onix.theme.Onix

/**
 * Cómo va la conexión en esta sesión de la app (lo alimenta OnixApp con [actualizar]).
 * - [huboRed]: hubo internet en algún momento desde que se abrió. false = se abrió sin internet: Inicio muestra
 *   solo lo tuyo y Explorar no muestra nada.
 * - [corte]: cuántas veces se ha ido la señal; la ✕ del aviso lo quita solo para ese corte.
 */
object Conexion {
    var enLinea by mutableStateOf(true)
        private set
    var huboRed by mutableStateOf(false)
        private set
    var corte by mutableIntStateOf(0)
        private set
    var descartado by mutableIntStateOf(-1)
    /** Volvió el internet hace un momento ("De vuelta en línea", unos segundos). */
    var deVuelta by mutableStateOf(false)

    private var iniciada = false

    /** true si es una vuelta del internet (para mostrar "De vuelta en línea"). */
    fun actualizar(hay: Boolean): Boolean {
        if (!iniciada) {
            iniciada = true
            enLinea = hay
            huboRed = hay
            return false
        }
        if (hay == enLinea) return false
        enLinea = hay
        return if (hay) {
            huboRed = true
            true
        } else {
            corte++
            deVuelta = false
            false
        }
    }

    /** Se abrió la app sin internet y no ha vuelto: solo lo que tienes en el celular. */
    val soloLocal: Boolean get() = !enLinea && !huboRed
}

/** Lleva a la pestaña Biblioteca (lo da OnixApp). Solo se usa cuando la persona toca el botón. */
val LocalIrABiblioteca = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * El aviso de arriba (debajo de la barra de FOSTER), como una notificación dentro de la app. Empuja el contenido
 * hacia abajo, no tapa nada. Sin conexión se queda hasta que lo quitas con la ✕; al volver el internet dice
 * "De vuelta en línea" un par de segundos.
 */
/** El aviso de "YouTube está apagado" se cierra hasta que se vuelva a abrir Foster. */
private var avisoYoutubeCerrado by androidx.compose.runtime.mutableStateOf(false)

@Composable
fun AvisoConexion() {
    val sinRed = !Conexion.enLinea && Conexion.descartado != Conexion.corte
    AnimatedVisibility(
        visible = sinRed,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        TarjetaAviso(
            icono = { Icon(Icons.Outlined.CloudOff, null, tint = Onix.current.palette.textSecondary, modifier = Modifier.size(20.dp)) },
            titulo = "Sin conexión",
            texto = if (Conexion.huboRed) "Estás viendo lo último que cargó. Para escuchar sin parar, ve a tu biblioteca."
            else "No tienes conexión. Aquí está solo lo tuyo: tus mixes y tu música descargada.",
            conBoton = true,
            onCerrar = { Conexion.descartado = Conexion.corte },
        )
    }
    // YouTube apagado en Ajustes: Inicio y Explorar quedan con lo tuyo; que se sepa por qué (se quita con la ✕).
    AnimatedVisibility(
        visible = Conexion.enLinea && !dev.moros.onix.data.Servicio.YOUTUBE.activo && !avisoYoutubeCerrado,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        TarjetaAviso(
            icono = { Icon(Icons.Outlined.CloudOff, null, tint = Onix.current.palette.textSecondary, modifier = Modifier.size(20.dp)) },
            titulo = "YouTube está apagado",
            texto = "Aquí solo sale lo tuyo. Puedes encenderlo en Ajustes → Servicios de internet.",
            conBoton = true,
            onCerrar = { avisoYoutubeCerrado = true },
        )
    }
    AnimatedVisibility(
        visible = Conexion.enLinea && Conexion.deVuelta,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        TarjetaAviso(
            icono = { Icon(Icons.Outlined.Wifi, null, tint = Onix.current.palette.textSecondary, modifier = Modifier.size(20.dp)) },
            titulo = "De vuelta en línea",
            texto = null,
            conBoton = false,
            onCerrar = null,
        )
    }
}

@Composable
private fun TarjetaAviso(
    icono: @Composable () -> Unit,
    titulo: String,
    texto: String?,
    conBoton: Boolean,
    onCerrar: (() -> Unit)?,
) {
    val o = Onix.current
    val p = o.palette
    val forma = RoundedCornerShape(o.cardRadius)
    val irABiblioteca = LocalIrABiblioteca.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
            .then(if (LocalHojaDeInicio.current != null) Modifier.tarjetaDeInicio(forma) else Modifier.border(1.dp, p.border, forma).background(p.surface, forma))
            .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = if (onCerrar != null) 0.dp else 16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.padding(top = 2.dp)) { icono() }
        Spacer(Modifier.size(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(titulo, size = o.text(15), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            if (texto != null) {
                Spacer(Modifier.height(4.dp))
                OnixText(texto, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 3, modifier = Modifier.fillMaxWidth())
            }
            if (conBoton) {
                Spacer(Modifier.height(16.dp))
                BotonContorno("Ir a la biblioteca", irABiblioteca)
            }
        }
        if (onCerrar != null) {
            ControlSlot(size = 40, onClick = onCerrar) {
                Icon(Icons.Filled.Close, "Quitar aviso", tint = p.textSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun BotonContorno(texto: String, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Box(
        Modifier
            .border(1.dp, p.borderStrong, RoundedCornerShape(o.cardRadius))
            .tocableHundido(onClick, 0.95f)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        OnixText(texto, size = o.text(14), color = p.textPrimary, weight = FontWeight.Medium)
    }
}

/** Explorar cuando se abrió la app sin internet: nada de internet, solo el camino a tu música. */
@Composable
fun ExplorarSinConexion() {
    val o = Onix.current
    val p = o.palette
    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.CloudOff, null, tint = p.textSecondary, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(16.dp))
        OnixText("No tienes conexión", size = o.text(18), color = p.textPrimary, weight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        OnixText(
            "Explorar necesita internet. Tu música descargada está en la biblioteca.",
            size = o.text(14), color = p.textSecondary, maxLines = 3,
        )
        Spacer(Modifier.height(24.dp))
        BotonContorno("Ir a la biblioteca", LocalIrABiblioteca.current)
    }
}
