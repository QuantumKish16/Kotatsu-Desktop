-dontwarn **
-dontnote **
-ignorewarnings
-dontobfuscate
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,Exceptions

# 1. Keep App Entry Point (main.kt compiles to MainKt)
-keep public class com.kishore.kotatsu.MainKt {
    public static void main(java.lang.String[]);
}

# 2. Keep Compose Runtime & Skiko JNI bindings
-keep class androidx.compose.runtime.** { *; }
-keep class org.jetbrains.skiko.** { *; }
-keep class com.jetbrains.skiko.** { *; }

# 3. Keep Kotlin Metadata & Coroutines
-keep class kotlin.Metadata { *; }
-keep class kotlinx.coroutines.** { *; }
-keepclassmembers class * implements kotlinx.coroutines.internal.MainDispatcherFactory { *; }

# 4. Keep Kotlinx Serialization models & serializers across split files (AppModels.kt, shared, etc.)
-keep class kotlinx.serialization.** { *; }
-keep,includedescriptorclasses class com.kishore.kotatsu.**$$serializer { *; }
-keepclassmembers class com.kishore.kotatsu.** {
    *** Companion;
}
-keepclasseswithmembers class com.kishore.kotatsu.** {
    *** serializer(...);
}

# 5. Keep Kotatsu parsers (dynamically loaded via DirectParsersAccess)
-keep class org.koitharu.kotatsu.parsers.DirectParsersAccess { *; }
-keep class * implements org.koitharu.kotatsu.parsers.MangaParser { *; }
-keep class org.koitharu.kotatsu.parsers.site.** { *; }
-keep class org.koitharu.kotatsu.parsers.model.** { *; }
