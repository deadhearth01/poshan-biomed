# Used by the release and preview builds. What is found by name at run time has to be kept
# by name; everything else may be renamed or dropped.

# Crash reports stay readable.
-keepattributes SourceFile,LineNumberTable

# Appwrite: its answers are filled in by Gson, which reads the fields and their generic types.
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
-keep class io.appwrite.** { *; }
-dontwarn io.appwrite.**
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# MediaPipe: its native code calls back into Java by name, and its settings travel as
# protobuf messages whose fields are read by reflection.
-keep class com.google.mediapipe.** { *; }
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-keep class com.google.protobuf.** { *; }
-keep class com.google.common.flogger.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**
-dontwarn com.google.common.flogger.**
-dontwarn com.google.auto.value.**
-dontwarn javax.annotation.processing.**
-dontwarn javax.lang.model.**
-dontwarn autovalue.shaded.**

# kotlinx.serialization, for the records on the phone.
-dontnote kotlinx.serialization.**
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

-dontwarn okhttp3.**
-dontwarn okio.**
