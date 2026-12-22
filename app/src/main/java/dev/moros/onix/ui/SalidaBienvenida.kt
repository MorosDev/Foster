package dev.moros.onix.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing

private val curvaSalida = CubicBezierEasing(0.45f, 0f, 0.75f, 0.4f)

// Al redondear el último fotograma, Compose puede no encontrar la raíz de la curva.
// Cerramos ese margen imperceptible sin cambiar la duración ni el resto del recorrido.
internal val SALE_RULETA = Easing { avance ->
    if (avance >= 0.999999f) 1f else curvaSalida.transform(avance)
}
