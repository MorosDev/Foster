package dev.moros.onix.data

import dev.moros.onix.data.Letras.Letra

/** Se conservan índices, silencios y repeticiones. Cada verso puede significar algo distinto. */
internal object TraduccionLetra {
    data class Verso(val indice: Int, val texto: String)
    fun bloques(letra: Letra): List<List<Verso>> {
        val lineas = when (letra) {
            is Letra.Simple -> letra.texto.lines()
            is Letra.Sincronizada -> letra.lineas.map { it.texto }
            else -> return emptyList()
        }
        val lista = mutableListOf<List<Verso>>()
        var grupo = mutableListOf<Verso>()
        fun cerrar() {
            if (grupo.isNotEmpty()) lista.add(grupo)
            grupo = mutableListOf()
        }
        lineas.forEachIndexed { i, texto ->
            if (texto.none { it.isLetterOrDigit() }) cerrar()
            else {
                if (grupo.size >= 10 || grupo.sumOf { it.texto.length + 1 } + texto.length > 2400) cerrar()
                grupo.add(Verso(i, texto))
            }
        }
        cerrar()
        return lista
    }

    fun alinear(versos: List<Verso>, traduccion: String): Map<Int, String>? {
        val lineas = traduccion.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lineas.size != versos.size) return null
        return versos.mapIndexed { i, v -> v.indice to lineas[i] }.toMap()
    }

    fun intercalar(letra: Letra, cambios: Map<Int, String>): Letra {
        fun par(i: Int, texto: String): String {
            val extra = cambios[i]?.trim().orEmpty()
            return if (extra.isBlank() || texto.trim().equals(extra, true)) texto else "$texto\n$extra"
        }
        return when (letra) {
            is Letra.Simple -> Letra.Simple(letra.texto.lines().mapIndexed(::par).joinToString("\n"))
            is Letra.Sincronizada -> Letra.Sincronizada(letra.lineas.mapIndexed { i, v -> v.copy(texto = par(i, v.texto)) })
            else -> letra
        }
    }
}
