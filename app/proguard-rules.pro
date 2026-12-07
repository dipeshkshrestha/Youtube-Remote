# Preserve line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable

# OkHttp / Okio (used transitively by Coil image loading)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
