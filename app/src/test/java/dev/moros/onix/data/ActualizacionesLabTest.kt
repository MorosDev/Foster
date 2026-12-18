package dev.moros.onix.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActualizacionesLabTest {
    @Test
    fun eligeElBuildPrivadoMasAltoYUsaElEndpointAutenticadoDelActivo() {
        val nueva = checkNotNull(Actualizaciones.elegirLab(JsonArray(listOf(release(303), release(305), release(304)))))
        assertEquals(305, nueva.build)
        assertEquals("https://api.github.com/repos/MorosDev/On-x/releases/assets/305", nueva.apk)
        assertEquals(42_000_000L, nueva.tamano)
        assertEquals("•  Cambio para lab", nueva.notas)
    }

    @Test
    fun omiteBorradoresReleasesEstablesYBetasDeOtrasRamas() {
        val releases = JsonArray(listOf(
            release(305, borrador = true),
            release(306, tag = "v3.43.4-build306", preliminar = false),
            release(307, tag = "onix2-automix-interna-48450429517"),
            release(308, preliminar = false),
        ))
        assertNull(Actualizaciones.elegirLab(releases))
    }

    @Test
    fun buscaUnaApkCompletaSiLaMasNuevaTodaviaNoEstaDisponible() {
        val releases = JsonArray(listOf(
            release(306, estado = "new"),
            release(307, archivo = "Onix2-build305.apk"),
            release(308, archivo = "Onix2-build308.zip"),
            release(305),
        ))
        assertEquals(305, Actualizaciones.elegirLab(releases)?.build)
    }

    private fun release(
        build: Int,
        tag: String = "onix2-build$build",
        archivo: String = "Onix2-build$build.apk",
        borrador: Boolean = false,
        preliminar: Boolean = true,
        estado: String = "uploaded",
    ): JsonElement = Json.parseToJsonElement(
        """
            {
              "tag_name": "$tag", "draft": $borrador, "prerelease": $preliminar,
              "body": "- Cambio para lab",
              "assets": [{"id": $build, "name": "$archivo", "size": 42000000, "state": "$estado"}]
            }
        """.trimIndent(),
    )
}
