# Reglas extra de R8. kotlinx.serialization ya trae las suyas.

# youtubedl-android (yt-dlp): usa reflexión y Jackson para leer la info de los videos.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.**
# commons-compress (lo usa youtubedl-android para descomprimir Python y yt-dlp) crea por reflexión
# las clases de campos extra del zip: sin esto R8 las borra y la preparación falla.
-keep class org.apache.commons.compress.** { *; }
-keep class org.apache.commons.io.** { *; }
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.ffmpeg.** { *; }

# NewPipe Extractor (consultas rápidas a YouTube). Reglas de su README + lo que usa por reflexión
# (patrones de "hace X días", Rhino para descifrar firmas, protobuf lite).
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn org.mozilla.javascript.engine.**
-dontwarn javax.script.**
-dontwarn java.beans.**
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-dontwarn com.google.protobuf.**
# Dependencias opcionales de jsoup y anotaciones que NewPipe referencia pero no necesita en Android.
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.**
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**
# Rhino trae un optimizador para Java de escritorio (jdk.dynalink) que en Android no existe ni se usa.
-dontwarn jdk.dynalink.**
-dontwarn org.mozilla.javascript.optimizer.**

# Nombres legibles en los errores (Ajustes avanzados → Último cierre inesperado): se sigue reduciendo la APK,
# pero sin cambiar nombres de clases ni quitar números de línea.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# LiteRT (recorta a la persona de una portada): su parte nativa busca sus clases por nombre. Si R8 junta o quita una, el motor no
# arranca y nadie se entera, porque sin recorte la portada sale completa.
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**
