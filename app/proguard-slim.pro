# R8 rules for the opt-in "slim" build type only (debug and release are not minified).
# Names are kept (no obfuscation) so DevLog stack traces stay readable and nothing that looks a
# class up by name can break.
-dontobfuscate

# Reached from native code (JNI) or by reflection: keep whole.
# sherpa-onnx (built-in voices)
-keep class com.k2fsa.sherpa.onnx.** { *; }
# Vosk speech recognition and JNA, which it uses to call the native library
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
# MediaPipe Tasks (hand and face landmarkers) and the protobuf classes it reads by reflection
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }

# Classes that only exist on desktop Java, referenced from code paths Android never runs
# (JNA's AWT helpers, an annotation processor that MediaPipe ships, MediaPipe profiling protos).
-dontwarn java.awt.**
-dontwarn javax.lang.model.**
-dontwarn com.google.mediapipe.proto.**

# The built-in voice's synthesis callback: sherpa-onnx's native code looks up
# invoke([F)Ljava/lang/Integer; on it by name, so R8 must not inline, merge or remove that method.
-keep class com.aksharlens.language.speech.SynthesisCallback { *; }

# Handwriting reader (data/handwriting): TFLite, ONNX Runtime and OpenCV call back into their
# Java classes from native code.
-keep class org.tensorflow.lite.** { *; }
-keep class ai.onnxruntime.** { *; }
-keep class org.opencv.** { *; }
