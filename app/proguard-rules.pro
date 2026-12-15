# ---------------------------------------------------------------------------
# Vulta — ProGuard / R8
# قاعده: حداقل قواعد لازم؛ هیچ -keep گسترده‌ای بدون دلیل.
# ---------------------------------------------------------------------------

# --- خوانایی استک‌تریس بدون افشای نام فایل ---
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions, RuntimeVisibleAnnotations, AnnotationDefault

# --- Argon2 (JNI): نام کلاس‌ها و متدهای native باید حفظ شوند ---
-keep class com.lambdapioneer.argon2kt.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# --- Tink: موتورهای رمزنگاری از طریق رجیستری و نام کلاس ساخته می‌شوند ---
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.api.client.http.**
-dontwarn javax.annotation.**
-dontwarn org.jetbrains.annotations.**

# --- kotlinx.serialization: نگه‌داشتن serializer تولیدشده ---
# (کتابخانه قواعد consumer خودش را دارد؛ این‌ها فقط برای کلاس‌های @Serializable پروژه است)
-keepclassmembers @kotlinx.serialization.Serializable class com.vulta.app.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

# --- Room ---
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-dontwarn androidx.room.paging.**

# --- WorkManager: Workerها با reflection ساخته می‌شوند ---
-keep class * extends androidx.work.ListenableWorker { <init>(...); }

# --- حذف کامل لاگ در release (هم‌راستا با سیاست Logx) ---
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
}
