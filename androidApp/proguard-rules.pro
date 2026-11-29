# Keep rules for Hikaria Android
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-keep class kotlin.Metadata { *; }

-keep class im.yunluo7.hikaria.model.** { *; }
-keep class im.yunluo7.hikaria.protocol.** { *; }
-keep class im.yunluo7.hikaria.service.** { *; }

-keep class io.socket.** { *; }
-dontwarn io.socket.**
-keep class okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.slf4j.**

-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

-keep class coil3.** { *; }
-dontwarn coil3.**
-dontwarn com.airbnb.lottie.**
-dontwarn androidx.media3.**

-keep class top.yukonga.miuix.** { *; }
-dontwarn top.yukonga.miuix.**

-dontwarn kotlinx.coroutines.**

# WorkManager / Room 通过反射实例化生成的 *_Impl 数据库类
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { <init>(); }
