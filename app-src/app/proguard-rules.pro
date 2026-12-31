# Yiayia Says release ProGuard rules.
# (The shipped v0.1.0 is a debug build; these are here for a future release.)

# Keep ONNX Runtime public API (loaded reflectively / via JNI).
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Tesseract OCR (dev.ffmpegkit-maintained:tesseract-android 5.5.0): the AAR
# ships NO consumer ProGuard rules, and libtesseract_jni.so binds to
# TesseractJNI's eight native methods by name (nativeInit/nativeSetImage/…).
# Keep the whole bridge package intact.
-keep class dev.ffmpegkit.tesseract.** { *; }

# whisper.cpp JNI bridge (libyiayia_says_speech.so): init/transcribe/release
# are bound by name from C++. The default optimize file already keeps native
# method names; this is an explicit belt-and-braces keep for the bridge object.
-keep class com.joe.yiayiasays.speech.WhisperNative { *; }

# kotlinx.serialization: keep generated serializers.
-keepclassmembers class * {
    ** serializable <-> *;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}