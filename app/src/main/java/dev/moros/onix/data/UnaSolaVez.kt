package dev.moros.onix.data

import java.util.concurrent.ConcurrentHashMap

/**
 * Algo que varios piden a la vez y basta con traer una vez: el primero lo trae, los demás esperan ese mismo resultado y
 * luego sale de memoria. Un fallo (null) no se guarda: el siguiente que lo pida lo intenta otra vez.
 */
internal class UnaSolaVez<V : Any> {
    private val listos = ConcurrentHashMap<String, V>()
    private val candados = ConcurrentHashMap<String, Any>()

    fun traer(clave: String, pedir: () -> V?): V? {
        listos[clave]?.let { return it }
        val r = synchronized(candados.computeIfAbsent(clave) { Any() }) {
            listos[clave] ?: pedir()?.also { listos[clave] = it }
        }
        if (r != null) candados.remove(clave)
        return r
    }
}
