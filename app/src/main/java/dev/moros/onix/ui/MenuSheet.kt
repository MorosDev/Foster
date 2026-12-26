package dev.moros.onix.ui

import dev.moros.onix.theme.tarjeta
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import dev.moros.onix.theme.BuiltInThemes
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.ConTema
import dev.moros.onix.data.BrillosElegidos
import dev.moros.onix.theme.EstiloRepro
import dev.moros.onix.theme.ReproductorElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import androidx.compose.ui.draw.clip
import dev.moros.onix.theme.OnixTheme
import dev.moros.onix.theme.resolve

/** Lo que se cambia desde Ajustes y el menú (lo demás del menú viejo ya no hacía nada y se quitó). */
class MenuActions(
    val onSelectTheme: (String) -> Unit,
    val onIncluirWhatsApp: (Boolean) -> Unit,
    val onDetenerAlCerrar: (Boolean) -> Unit,
)

/** Una acción de la canción que suena que el diseño puesto no trae a la vista. */
class AccionMenu(val icono: androidx.compose.ui.graphics.vector.ImageVector, val nombre: String, val valor: String, val alTocar: () -> Unit)

/**
 * El ⋮ del reproductor: solo lo del reproductor. Arriba temporizador, velocidad y ecualizador con su valor, y lo que el diseño puesto
 * no enseña ([deMas]); luego el diseño, cómo se ve y un paso a las opciones de la canción, que también salen tocando el título (o la
 * rueda, manteniéndolo). El tema y lo demás viven en Ajustes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuSheet(
    onDismiss: () -> Unit,
    onTemporizador: () -> Unit,
    onVelocidad: () -> Unit,
    onEcualizador: () -> Unit,
    velocidad: Float = 1f,
    /** Reproductor predeterminado: dónde van las herramientas y cómo se ve la letra. */
    herramientasReproductor: Boolean = false,
    onOpcionesCancion: (() -> Unit)? = null,
    sonando: dev.moros.onix.data.Song? = null,
    deMas: List<AccionMenu> = emptyList(),
) = ConTema(Onix.hoja) {
    val e = Onix.inicio
    val o = Onix.current
    val context = androidx.compose.ui.platform.LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = e.hoja,
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(Modifier.padding(vertical = 8.dp).size(width = 36.dp, height = 4.dp).background(e.linea, RoundedCornerShape(2.dp)))
        },
    ) {
        ConLetraElegida {
            Column(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
            ) {
                Sec("El reproductor")
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CuadroMenu(IconosAjustes.temporizador, "Temporizador", textoTemporizador() ?: "Apagado", Modifier.weight(1f), onTemporizador)
                    CuadroMenu(IconosAjustes.velocidad, "Velocidad", if (velocidad == 1f) "1×" else "${velocidad}×", Modifier.weight(1f), onVelocidad)
                    CuadroMenu(IconosAjustes.ecualizador, "Ecualizador", textoEcualizador().substringAfter(" · "), Modifier.weight(1f), onEcualizador)
                }
                // De tres en tres; si el último renglón trae menos, se ensanchan para que no quede un hueco.
                deMas.chunked(3).forEach { tres ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tres.forEach { CuadroMenu(it.icono, it.nombre, it.valor, Modifier.weight(1f), it.alTocar) }
                    }
                }
                if (herramientasReproductor) {
                    // En Disco la letra va siempre encima del vinilo y las herramientas no tienen otro lugar: solo queda el tamaño.
                    val enDisco = o.source.reproductor.diseno == dev.moros.onix.theme.DisenoReproductor.VINILO
                    val clasico = !enDisco && ReproductorElegido.estilo == EstiloRepro.CLASICO
                    if (!enDisco) {
                        Sec("Diseño")
                        ElegirReproductor(sonando)
                    }
                    Sec("Letra")
                    ElegirLetra(sonando, deDentro = clasico)
                    sonando?.let { s -> Column(Modifier.padding(top = 8.dp)) { RecortadaOCompleta(s) } }
                    // Las que llenan la pantalla traen su propio tamaño.
                    val conTamano = !LetraReproductor.estilo.value.enEscena
                    // Las herramientas son del Clásico: los demás diseños (y Disco) ya traen los suyos.
                    val tamano: @Composable (androidx.compose.ui.graphics.Color) -> Unit = { caja ->
                        Seg(LetraReproductor.TAMANOS.indices.map { it to LetraReproductor.TAMANOS[it] }, LetraReproductor.tamano.intValue, caja = caja) {
                            LetraReproductor.ponerTamano(context, it)
                        }
                    }
                    if (puedeDibujarse) {
                        Sec("Portada")
                        val arte = dev.moros.onix.data.rememberArtwork(sonando?.uri, 232.dp)
                        // Solo si la que suena es de las hechas a mano: en las demás sería un interruptor que no hace nada.
                        val receta = rememberReceta(arte)
                        if (receta != null) Caja { AjusteAMano(sonando, receta) }
                        Caja { AjusteDeBrillos(sonando, rememberBrillos(arte, hace = BrillosElegidos.activo && !dev.moros.onix.data.ModoLigero.activo, deCual = sonando?.uri), aMano = receta != null) }
                    }
                    if (clasico) {
                        Sec("Cómo se ve")
                        Caja {
                            EtiquetaMenu("Herramientas", primera = true)
                            Seg(listOf(true to "Abajo", false to "Lateral"), HerramientasReproductor.abajo.value) { HerramientasReproductor.poner(context, it) }
                            EtiquetaMenu("Salida de audio")
                            Seg(VistaSalida.entries.map { it to it.titulo }, VistaSalida.actual.value) { VistaSalida.poner(context, it) }
                            if (conTamano) {
                                EtiquetaMenu("Tamaño de la letra")
                                tamano(e.fondo)
                            }
                        }
                    } else if (conTamano) {
                        Sec("Tamaño de la letra")
                        Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) { tamano(e.grupoHoja) }
                    }
                }
                onOpcionesCancion?.let { abrir ->
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).tarjeta(RoundedCornerShape(16.dp), e.grupoHoja)
                            .clickableSinOnda(abrir).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            OnixText("Opciones de la canción", size = o.text(15), color = e.texto, weight = FontWeight.SemiBold,
                                align = androidx.compose.ui.text.style.TextAlign.Start, modifier = Modifier.fillMaxWidth())
                            OnixText("También tocando el título (mantenlo para la rueda)", size = o.text(13), color = e.tenue,
                                align = androidx.compose.ui.text.style.TextAlign.Start, maxLines = 2, modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.width(8.dp))
                        Chevron()
                    }
                }
            }
        }
    }
}

@Composable
private fun CuadroMenu(icono: androidx.compose.ui.graphics.vector.ImageVector, nombre: String, valor: String, modifier: Modifier, onClick: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    Column(
        modifier.height(96.dp).tarjeta(RoundedCornerShape(16.dp), e.grupoHoja).clickableSinOnda(onClick).padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        androidx.compose.material3.Icon(icono, null, tint = e.texto, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(8.dp))
        OnixText(nombre, size = o.text(13), color = e.texto, weight = FontWeight.SemiBold, maxLines = 1)
        OnixText(valor, size = o.text(12), color = e.tenue, maxLines = 1)
    }
}

@Composable
private fun EtiquetaMenu(texto: String, primera: Boolean = false) {
    OnixText(texto, size = Onix.current.text(13), color = Onix.inicio.tenue, weight = FontWeight.SemiBold,
        align = androidx.compose.ui.text.style.TextAlign.Start,
        modifier = Modifier.fillMaxWidth().padding(top = if (primera) 0.dp else 16.dp, bottom = 8.dp))
}

@Composable
internal fun Seccion(titulo: String) {
    val o = Onix.current
    OnixText(
        titulo,
        size = o.text(11),
        color = o.palette.textSecondary,
        letterSpacing = 3.sp,
        title = true,
        modifier = Modifier.fillMaxWidth().padding(bottom = o.space(1)),
        align = androidx.compose.ui.text.style.TextAlign.Start,
    )
}

@Composable
internal fun Etiqueta(texto: String) {
    val o = Onix.current
    OnixText(
        texto,
        size = o.text(12),
        color = o.palette.textSecondary,
        align = androidx.compose.ui.text.style.TextAlign.Start,
        modifier = Modifier.fillMaxWidth().padding(top = o.space(2), bottom = o.space(1)),
    )
}

/** Fila de opciones de texto, una elegida. */
@Composable
internal fun <T> Opciones(opciones: List<Pair<T, String>>, elegido: T, onPick: (T) -> Unit) {
    val o = Onix.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(o.space(1))) {
        opciones.forEach { (valor, nombre) ->
            Opcion(elegido = valor == elegido, onClick = { onPick(valor) }, modifier = Modifier.weight(1f), alto = 48) {
                OnixText(
                    nombre,
                    size = o.text(13),
                    color = if (valor == elegido) o.palette.textPrimary else o.palette.textSecondary,
                    weight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
internal fun Opcion(
    elegido: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    alto: Int = 56,
    content: @Composable () -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    Box(
        modifier
            .height(alto.dp)
            .border(
                if (elegido) 2.dp else 1.dp,
                if (elegido) p.textPrimary else p.border,
                RoundedCornerShape(o.cardRadius),
            )
            .clickableSinOnda(onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
internal fun Accion(texto: String, onClick: () -> Unit) {
    val o = Onix.current
    Box(
        Modifier.fillMaxWidth().clickableSinOnda(onClick).padding(vertical = 14.dp),
    ) {
        OnixText(
            texto,
            size = o.text(15),
            color = o.palette.textPrimary,
            weight = FontWeight.Medium,
            align = androidx.compose.ui.text.style.TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
