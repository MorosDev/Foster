package dev.moros.onix

import android.app.Application
import dev.moros.onix.data.Servicios

/** Lo que debe estar listo en CUALQUIER proceso de Foster (pantalla, servicio de música, Workers) antes de todo. */
class Aplicacion : Application() {
    override fun onCreate() {
        super.onCreate()
        Servicios.iniciar(this)
    }
}
