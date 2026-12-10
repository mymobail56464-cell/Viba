# Biva Connect ProGuard / R8 Rules for Release Distribution (APK / AAB)

# Preserve data models and Appwrite mapper classes
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep class com.example.data.model.** { *; }
-keep class com.example.data.appwrite.** { *; }

# WebRTC native & reflection classes
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# OkHttp & Okio for Appwrite REST / Storage / Realtime WebSocket
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
