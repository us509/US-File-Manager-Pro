-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn com.usman.usfilemanager.**
-dontwarn net.lingala.zip4j.**
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn org.brotli.**
-dontwarn com.github.luben.**
-dontwarn org.osgi.**
-dontwarn org.jetbrains.**
-dontwarn kotlin.**
-dontwarn javax.naming.**
-dontwarn java.lang.invoke.**
-dontwarn java.lang.management.**

-keep public class * extends android.app.Activity
-keep public class * extends android.app.job.JobService
-keep public class * extends android.content.ContentProvider

-keep class com.usman.usfilemanager.MainActivity$UpdateCheckJobService { *; }
-keep class com.usman.usfilemanager.FileCore$ApkShareProvider { *; }
-keep class com.usman.usfilemanager.FileCore$** { *; }
-keep class com.usman.usfilemanager.MediaViewers$** { *; }

-keep class org.apache.commons.compress.archivers.sevenz.** { *; }
-keep class org.tukaani.xz.** { *; }
-keep class net.lingala.zip4j.model.** { *; }
