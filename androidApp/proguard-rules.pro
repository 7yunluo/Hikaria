# R8 optimization & narrow keep rules for Hikaria Android
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Socket.IO & Engine.IO use internal reflection for transports/emitters and do not ship consumer rules
-keep class io.socket.** { *; }
-dontwarn io.socket.**

# WebRTC JNI bindings and reflection callbacks
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# WorkManager instantiates ListenableWorker subclasses via reflection
-keep class im.yunluo7.hikaria.service.BridgeKeepAliveWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# WorkManager / Room instantiates generated *_Impl database classes via reflection
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { <init>(); }

# Suppress optional-platform warnings (OkHttp, Coil 3, and WorkManager ship consumer keep rules;
# BouncyCastle Ed25519, Miuix, and Hikaria models/protocol use direct calls with no reflection)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.slf4j.**
-dontwarn org.bouncycastle.**
-dontwarn coil3.**
-dontwarn com.airbnb.lottie.**
-dontwarn androidx.media3.**
-dontwarn top.yukonga.miuix.**
-dontwarn kotlinx.coroutines.**
