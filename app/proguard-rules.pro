# Keep Kotlinx Serialization generated serializers & DTOs
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.piccio.app.**$$serializer { *; }
-keepclassmembers class com.piccio.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.piccio.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.piccio.app.data.model.** { *; }

# Keep Android components instantiated via reflection from AndroidManifest.xml
-keep class com.piccio.app.PiccioApplication { *; }
-keep class com.piccio.app.MainActivity { *; }
-keep class com.piccio.app.core.notifications.** { *; }
-keep class com.piccio.app.core.music.MusicPlaybackService { *; }
-keep class androidx.emoji2.emojipicker.** { *; }
-keep class com.journeyapps.barcodescanner.** { *; }
-keep class com.google.zxing.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.** { *; }
-keep class org.schabi.newpipe.extractor.** { *; }

# Keep native JNI bindings for Signal, SQLCipher, WebRTC, and LiveKit
-keep class org.signal.libsignal.** { *; }
-keep class net.zetetic.** { *; }
-keep class org.webrtc.** { *; }
-keep class livekit.org.webrtc.** { *; }
-keep class io.livekit.** { *; }
-keep class com.google.firebase.messaging.** { *; }

# Suppress optional non-Android transitive dependency warnings in R8
-dontwarn org.mozilla.javascript.**
-dontwarn org.schabi.newpipe.extractor.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn java.lang.instrument.**
-dontwarn javax.naming.**
-dontwarn kotlin.jvm.internal.**
-dontwarn org.signal.libsignal.**
-dontwarn io.livekit.**
-dontwarn livekit.org.webrtc.**
