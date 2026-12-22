# Room and Hilt ship their own consumer rules. Add app-specific keeps here.

# sherpa-onnx (P14 part B): its native code looks these Kotlin classes up by name and reads their fields. Renaming or stripping
# them breaks voice in release builds only.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# MediaPipe LLM Inference (the text model): its AAR ships no consumer rules. The native code calls these classes by name, and protobuf
# lite finds message fields by name through reflection. Without this the model fails to load in release and internal builds only.
-keep class com.google.mediapipe.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }
# Only for image prompts, a separate MediaPipe library the app doesn't include or use.
-dontwarn com.google.mediapipe.framework.image.**
