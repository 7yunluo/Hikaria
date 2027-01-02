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
-keep class im.yunluo7.hikaria.service.AiBriefingWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# WorkManager / Room instantiates generated *_Impl database classes via reflection
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { <init>(); }

# SafeSelectionContainer proxies SelectionRegistrar to normalize inverted RTL subselections
-keep class androidx.compose.foundation.text.selection.SelectionRegistrarKt {
    public static androidx.compose.runtime.ProvidableCompositionLocal getLocalSelectionRegistrar();
}
-keep interface androidx.compose.foundation.text.selection.SelectionRegistrar { *; }
-keep class androidx.compose.foundation.text.selection.Selection {
    public androidx.compose.foundation.text.selection.Selection$AnchorInfo getStart();
    public androidx.compose.foundation.text.selection.Selection$AnchorInfo getEnd();
    public boolean getHandlesCrossed();
    public androidx.compose.foundation.text.selection.Selection copy(androidx.compose.foundation.text.selection.Selection$AnchorInfo, androidx.compose.foundation.text.selection.Selection$AnchorInfo, boolean);
}
-keep class androidx.compose.foundation.text.selection.Selection$AnchorInfo {
    public androidx.compose.ui.text.style.ResolvedTextDirection getDirection();
    public int getOffset();
    public long getSelectableId();
    public androidx.compose.foundation.text.selection.Selection$AnchorInfo copy(androidx.compose.ui.text.style.ResolvedTextDirection, int, long);
}
-keep class androidx.collection.LongObjectMap {
    public boolean isEmpty();
    public int getSize();
    public void forEach(kotlin.jvm.functions.Function2);
}
-keep class androidx.collection.MutableLongObjectMap {
    public <init>(int);
    public void set(long, java.lang.Object);
}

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
