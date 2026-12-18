package dev.moros.onix.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource

/**
 * Una imagen de `res/drawable-nodpi` buscada por NOMBRE. Las fotos de fondo no están en el repo público (se agregan
 * al compilar); si falta, se dibuja un fondo oscuro en su lugar y la app compila y funciona igual.
 */
@Composable
internal fun ImagenOpcional(
    nombre: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    colorFilter: ColorFilter? = null,
) {
    val context = LocalContext.current
    val id = remember(nombre) { context.resources.getIdentifier(nombre, "drawable", context.packageName) }
    if (id != 0) {
        Image(painterResource(id), null, modifier = modifier, contentScale = contentScale, alignment = alignment, colorFilter = colorFilter)
    } else {
        Box(modifier.background(Brush.verticalGradient(listOf(Color(0xFF2A292E), Color(0xFF0B0B0D)))))
    }
}
