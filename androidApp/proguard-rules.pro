# Koin reflects on classes that resolve from the DI graph at runtime.
-keep class com.zenithai.** { *; }
-keep class com.maxrave.** { *; }
-keep class org.simpmusic.** { *; }
-keep class com.my.kizzy.** { *; }

# Room generated code / KSP.
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.**

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class **$$serializer { *** INSTANCE; }

# org.mozilla.javascript (Rhino, pulled in transitively by a scraper dependency) statically
# references desktop-only java.beans.* introspection APIs that don't exist on Android — R8
# can't verify them, but the code paths that use them are never reached at runtime here.
-dontwarn java.beans.BeanDescriptor
-dontwarn java.beans.BeanInfo
-dontwarn java.beans.IntrospectionException
-dontwarn java.beans.Introspector
-dontwarn java.beans.PropertyDescriptor
-dontwarn javax.script.ScriptEngineFactory
