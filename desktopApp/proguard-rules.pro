-dontwarn **
-dontnote **
-ignorewarnings
-dontobfuscate
-optimizations !code/simplification/arithmetic,!code/simplification/cast,!field/*,!class/merging/*
-optimizationpasses 2
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,Exceptions

# 1. Keep App Entry Point
-keep public class com.kishore.kotatsu.MainKt {
    public static void main(java.lang.String[]);
}

# 2. Keep Compose Runtime & Skiko JNI bindings
-keep class androidx.compose.runtime.** { *; }
-keep class org.jetbrains.skiko.** { *; }

# 3. Keep Kotlin Metadata & Coroutines
-keep class kotlin.Metadata { *; }
-keep class kotlinx.coroutines.** { *; }
-keepclassmembers class * implements kotlinx.coroutines.internal.MainDispatcherFactory { *; }

# 4. Keep Kotlinx Serialization models & serializers (UserDataStore)
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class com.kishore.kotatsu.** {
    *** Companion;
}
-keepclasseswithmembers class com.kishore.kotatsu.** {
    *** serializer(...);
}

# 5. Keep Kotatsu parsers, OkHttp, Coil, and Jsoup
-keep class org.koitharu.kotatsu.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep class coil3.** { *; }
-keep class org.jsoup.** { *; }
