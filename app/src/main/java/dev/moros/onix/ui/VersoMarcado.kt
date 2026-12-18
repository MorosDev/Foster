package dev.moros.onix.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import dev.moros.onix.data.Letras

internal fun Letras.Linea.marcada(posicion: Long?, color: Color, textoVisible: String = texto): AnnotatedString {
    if (marcas.isEmpty() || posicion == null) return AnnotatedString(textoVisible.ifBlank { "♪" })
    val original = textoVisible.substringBefore('\n').length
    val fin = marcas.lastOrNull { it.ms <= posicion }?.fin ?: 0
    return buildAnnotatedString {
        append(textoVisible)
        if (fin in 0 until original) addStyle(SpanStyle(color = color.copy(alpha = color.alpha * 0.47f)), fin, original)
    }
}
