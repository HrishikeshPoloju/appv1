# EduBridge Release ProGuard / R8 Rules
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Keep app data models & enums intact for runtime reflection/serialization
-keep class com.schoolapp.android.data.** { *; }
-keep class com.schoolapp.android.notifications.** { *; }

# Keep Firebase Messaging Service
-keep class * extends com.google.firebase.messaging.FirebaseMessagingService { *; }

# Keep Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# Keep AndroidX & Coil safely
-dontwarn coil.**
-dontwarn okhttp3.**
-dontwarn okio.**
