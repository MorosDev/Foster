package dev.moros.onix.playback

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * Lo que Automix ya oyó de cada canción. Leer el final y el principio cuesta varios segundos de procesador en un celular
 * modesto y el resultado siempre es el mismo: se guarda y no se vuelve a hacer. Son unos kilobytes por canción.
 *
 * El formato es binario y propio: solo lo lee la misma versión ([VERSION]); con otra, se analiza de nuevo.
 */
internal object AnalisisGuardado {
    /** Subirla cuando cambie lo que se mide o cómo. */
    private const val VERSION = 3
    private const val MAXIMO = 1_000

    private fun carpeta(c: Context) = File(c.filesDir, "automix")

    /** Todo lo que cambia el resultado va en la clave. */
    fun clave(final: Boolean, uri: String, armonia: Boolean, vozMs: Long?) =
        listOf(if (final) "f" else "i", uri, armonia, vozMs ?: -1).joinToString("|")

    private fun archivo(c: Context, clave: String) =
        File(carpeta(c), java.util.UUID.nameUUIDFromBytes(clave.toByteArray()).toString())

    fun final(c: Context, clave: String, duracionMs: Long): FinalAutomix? = leer(c, clave) { leerFinal(it, duracionMs) }
    fun inicio(c: Context, clave: String): InicioAutomix? = leer(c, clave) { leerInicio(it) }

    private fun <T> leer(c: Context, clave: String, como: (ByteArray) -> T?): T? {
        val f = archivo(c, clave)
        if (!f.exists()) return null
        val r = runCatching { como(f.readBytes()) }.getOrNull()
        // Recién usada: es de las últimas en irse.
        if (r == null) f.delete() else f.setLastModified(System.currentTimeMillis())
        return r
    }

    fun guardar(c: Context, clave: String, datos: ByteArray) {
        runCatching {
            val dir = carpeta(c).also { it.mkdirs() }
            val f = archivo(c, clave)
            val tmp = File(dir, f.name + ".tmp")
            tmp.writeBytes(datos)
            tmp.renameTo(f)
            val todos = dir.listFiles().orEmpty()
            if (todos.size > MAXIMO) todos.sortedBy { it.lastModified() }.take(todos.size - MAXIMO * 9 / 10).forEach { it.delete() }
        }
    }

    fun escribir(r: FinalAutomix, duracionMs: Long): ByteArray = bytes {
        writeLong(duracionMs)
        largo(r.finAudibleMs)
        comun(r.ritmo, r.energia, r.lectura, r.tono, r.rejilla, r.puntoMs, r.timbre)
    }

    fun escribir(r: InicioAutomix): ByteArray = bytes {
        largo(r.posicionMs)
        comun(r.ritmo, r.energia, r.lectura, r.tono, r.rejilla, r.puntoMs, r.timbre)
    }

    internal fun leerFinal(b: ByteArray, duracionMs: Long): FinalAutomix? = abrir(b)?.run {
        // Android y el reproductor no siempre dicen lo mismo de un archivo, pero difieren en milésimas. Más que eso, es otro audio.
        if (kotlin.math.abs(readLong() - duracionMs) > 500) return null
        val fin = largo()
        val x = comun()
        FinalAutomix(fin, x.ritmo, energia = x.energia, lectura = x.lectura, tono = x.tono, rejilla = x.rejilla, puntoMs = x.punto, timbre = x.timbre)
    }

    internal fun leerInicio(b: ByteArray): InicioAutomix? = abrir(b)?.run {
        val posicion = largo() ?: 0L
        val x = comun()
        InicioAutomix(posicion, x.ritmo, energia = x.energia, lectura = x.lectura, tono = x.tono, rejilla = x.rejilla, puntoMs = x.punto, timbre = x.timbre)
    }

    private class Comun(val ritmo: LecturaPulso?, val energia: EnergiaAutomix?, val lectura: String?, val tono: TonalidadAutomix?,
        val rejilla: RejillaAutomix.Resultado?, val punto: Long?, val timbre: FloatArray?)

    private fun bytes(cuerpo: DataOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().also { o -> DataOutputStream(o).run { writeInt(VERSION); cuerpo(); flush() } }.toByteArray()

    private fun abrir(b: ByteArray) = DataInputStream(ByteArrayInputStream(b)).takeIf { it.readInt() == VERSION }

    private fun DataOutputStream.largo(v: Long?) { writeBoolean(v != null); if (v != null) writeLong(v) }
    private fun DataInputStream.largo(): Long? = if (readBoolean()) readLong() else null
    private fun DataOutputStream.texto(v: String?) { writeBoolean(v != null); if (v != null) writeUTF(v.take(8_000)) }
    private fun DataInputStream.texto(): String? = if (readBoolean()) readUTF() else null
    private fun DataOutputStream.flotantes(v: FloatArray) { writeInt(v.size); v.forEach { writeFloat(it) } }
    private fun DataInputStream.flotantes() = FloatArray(readInt().also { require(it in 0..4_000) }) { readFloat() }

    private fun DataOutputStream.pulso(p: PulsoAutomix?) {
        writeBoolean(p != null)
        if (p == null) return
        writeDouble(p.periodoMs); writeDouble(p.referenciaMs); writeLong(p.primerGolpeMs); writeLong(p.ultimoGolpeMs); writeDouble(p.confianza)
    }

    private fun DataInputStream.pulso(): PulsoAutomix? =
        if (readBoolean()) PulsoAutomix(readDouble(), readDouble(), readLong(), readLong(), readDouble()) else null

    private fun DataOutputStream.comun(ritmo: LecturaPulso?, energia: EnergiaAutomix?, lectura: String?, tono: TonalidadAutomix?,
        rejilla: RejillaAutomix.Resultado?, punto: Long?, timbre: FloatArray?) {
        writeBoolean(ritmo != null)
        if (ritmo != null) {
            pulso(ritmo.pulso)
            texto(ritmo.motivoDescarte)
            writeInt(ritmo.acentos.size)
            ritmo.acentos.forEach { writeLong(it.ms); writeFloat(it.fuerza); writeBoolean(it.percusion) }
            texto(ritmo.diagnostico)
        }
        writeBoolean(energia != null)
        energia?.escribir(this)
        texto(lectura)
        writeBoolean(tono != null)
        if (tono != null) { writeInt(tono.tonica); writeBoolean(tono.menor) }
        writeBoolean(rejilla != null)
        if (rejilla != null) { pulso(rejilla.pulso); flotantes(rejilla.compas.graves); flotantes(rejilla.compas.agudos) }
        largo(punto)
        writeBoolean(timbre != null)
        if (timbre != null) flotantes(timbre)
    }

    private fun DataInputStream.comun(): Comun {
        val ritmo = if (!readBoolean()) null else {
            val p = pulso()
            val motivo = texto()
            val acentos = List(readInt().also { require(it in 0..5_000) }) { AcentoAutomix(readLong(), readFloat(), readBoolean()) }
            LecturaPulso(p, motivo, acentos, texto())
        }
        val energia = if (readBoolean()) EnergiaAutomix.leer(this) else null
        val lectura = texto()
        val tono = if (readBoolean()) TonalidadAutomix(readInt(), readBoolean()) else null
        val rejilla = if (readBoolean()) RejillaAutomix.Resultado(pulso()!!, CompasAutomix(flotantes(), flotantes())) else null
        return Comun(ritmo, energia, lectura, tono, rejilla, largo(), if (readBoolean()) flotantes() else null)
    }
}
