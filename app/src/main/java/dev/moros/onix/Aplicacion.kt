package dev.moros.onix

import android.app.Application
import dev.moros.onix.data.Artwork
import dev.moros.onix.data.ImagenRemota
import dev.moros.onix.data.Servicios

/** Lo que debe estar listo en CUALQUIER proceso de Foster (pantalla, servicio de música, Workers) antes de todo. */
class Aplicacion : Application() {
    override fun onCreate() {
        super.onCreate()
        Servicios.iniciar(this)
    }

    /**
     * Fuera de la vista, las portadas en memoria no sirven de nada y son lo que más ocupa. Si el celular anda justo, soltar
     * esto a tiempo evita que Android cierre Foster con la música sonando. Al volver se leen otra vez del celular.
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val parte = when {
            level >= TRIM_MEMORY_BACKGROUND -> 0.1f
            level >= TRIM_MEMORY_UI_HIDDEN -> 0.4f
            else -> return
        }
        Artwork.aflojar(parte)
        ImagenRemota.aflojar(parte)
    }
}
