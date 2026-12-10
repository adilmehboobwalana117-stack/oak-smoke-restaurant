# Oak & Smoke Restaurant Hasilpur — ProGuard / R8 Release Keep Rules
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault,*Annotation*

# Preserve Firestore POJO data models & enums for reflection-based toObject() deserialization
-keepclassmembers class com.example.data.** { *; }
-keep class com.example.data.** { *; }
-keep class com.google.firebase.Timestamp { *; }
-keep class com.google.firebase.firestore.** { *; }

# Preserve ZXing QR Code encoder classes
-keep class com.google.zxing.** { *; }

# Preserve Credential Manager & Google Sign-In ID token classes for Play Console release builds
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.google.android.play.core.** { *; }
