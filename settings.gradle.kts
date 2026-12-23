pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // El espejo de Maven Central que mantiene Google, con los mismos archivos. Va antes porque Maven Central les pone
        // un tope de descargas a las máquinas de GitHub y la compilación fallaba sin tener nada malo.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        // Solo para NewPipe Extractor (y su nanojson): nada más se baja de JitPack.
        maven("https://jitpack.io") {
            content {
                includeGroup("com.github.teamnewpipe")
                includeGroup("com.github.TeamNewPipe")
            }
        }
    }
}

rootProject.name = "Onix"
include(":app")
