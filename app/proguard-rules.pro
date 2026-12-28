# Preserve attributes required by Kotlin, Coroutines, and Ktor reflection/metadata
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Ktor Server Core & CIO engine
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**
-dontwarn io.netty.**
-dontwarn org.slf4j.**
-dontwarn org.apache.log4j.**
-dontwarn java.lang.management.**
-dontwarn javax.naming.**
-dontwarn javax.script.**

# Kotlinx Coroutines
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.**

# ZXing Core
-keep class com.google.zxing.qrcode.** { *; }
-keep class com.google.zxing.common.** { *; }
-keep class com.google.zxing.EncodeHintType { *; }
-keep class com.google.zxing.BarcodeFormat { *; }
-dontwarn com.google.zxing.**

# SetuLAN models (keep names clean if serialized in future builds)
-keep class in.satishyadav.setulan.data.model.** { *; }
