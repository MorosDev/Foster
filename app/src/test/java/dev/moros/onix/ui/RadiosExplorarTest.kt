package dev.moros.onix.ui

import androidx.compose.foundation.lazy.LazyListScope
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test

class RadiosExplorarTest {
    @Test fun ambasSeccionesRegistranItemsConClavesDistintas() {
        val claves = mutableListOf<Any?>()
        val tipo = LazyListScope::class.java
        val lista = Proxy.newProxyInstance(tipo.classLoader, arrayOf(tipo)) { _, metodo, argumentos ->
            check(metodo.name == "item")
            claves.add(argumentos[0])
            null
        } as LazyListScope
        lista.seccionRadio(RadioExplorar.EN_VIVO) {}
        lista.seccionRadio(RadioExplorar.DE_ARTISTAS) {}
        assertEquals(2, claves.toSet().size)
    }
}
