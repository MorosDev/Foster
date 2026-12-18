package dev.moros.onix.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive

/** Lee solo secuencias de palabras sencillas. No interpreta tipos, referencias ni etiquetas YAML.
 * Si el texto o el tiempo no coincide con el LRC, se conserva la sincronización por verso. */
internal object MarcasLetra {
    private fun texto(valor: String): String = when {
        valor.startsWith('"') -> Json.parseToJsonElement(valor).jsonPrimitive.content
        valor.startsWith("'") && valor.endsWith("'") -> valor.drop(1).dropLast(1).replace("''", "'")
        else -> valor
    }

    fun agregar(lineas: List<Letras.Linea>, documento: String?): List<Letras.Linea> {
        if (documento.isNullOrBlank() || documento.length > 512_000) return lineas
        val tiempos = mutableMapOf<Long, List<Letras.Marca>>()
        val indice = lineas.associateBy { it.ms }
        var nivel = -1
        var palabra = -1
        var parte = ""
        var inicio = -1L
        val grupo = mutableListOf<Pair<Long, String>>()
        fun terminarPalabra() {
            if (parte.isNotEmpty() && inicio >= 0) grupo.add(inicio to parte)
            parte = ""
            inicio = -1L
        }
        fun terminarGrupo() {
            terminarPalabra()
            if (grupo.isNotEmpty()) {
                val ms = grupo.first().first
                val linea = (0..10).firstNotNullOfOrNull { d -> indice[ms - d] ?: indice[ms + d] }
                if (linea != null && grupo.zipWithNext().all { (a, b) -> a.first <= b.first } &&
                    grupo.joinToString("") { it.second } == linea.texto) {
                    var fin = 0
                    tiempos[linea.ms] = grupo.map { (t, p) -> fin += p.length; Letras.Marca(t, fin) }
                }
            }
            grupo.clear()
            palabra = -1
            nivel = -1
        }
        return runCatching {
            for (l in documento.lineSequence()) {
                val item = l.trimStart()
                if (item.isBlank()) continue
                val sangria = l.length - item.length
                val nueva = item.startsWith("- ")
                if (nivel >= 0 && (sangria < nivel || (sangria == nivel && !nueva))) terminarGrupo()
                if (item.trimEnd() == "words:") { nivel = sangria; continue }
                if (nivel < 0) continue
                if (nueva) {
                    if (palabra >= 0 && sangria < palabra) { terminarGrupo(); continue }
                    terminarPalabra()
                    palabra = sangria
                }
                if (palabra < 0) continue
                val campo = item.removePrefix("- ").trim()
                when (campo.substringBefore(':')) {
                    "text" -> parte = texto(campo.substringAfter(':').trim())
                    "start_ms" -> inicio = campo.substringAfter(':').trim().toLong()
                }
            }
            terminarGrupo()
            lineas.map { linea -> tiempos[linea.ms]?.let { linea.copy(marcas = it) } ?: linea }
        }.getOrDefault(lineas)
    }
}
