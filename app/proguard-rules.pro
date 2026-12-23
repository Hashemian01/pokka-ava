# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Keep PokkaNative JNI entry points and callbacks invoked from Rust (libpokka_jni.so)
-keep class com.example.tts.PokkaNative {
    public static <fields>;
    native <methods>;
}
-keep interface com.example.tts.PokkaPcmCallback {
    public boolean onPcmChunk(short[], int, int);
}
-keepclassmembers class * implements com.example.tts.PokkaPcmCallback {
    public boolean onPcmChunk(short[], int, int);
}

# Keep Room generated database implementation and entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep exported Android TextToSpeechService implementation
-keep public class com.example.tts.PokkaTtsService {
    public <init>();
}


