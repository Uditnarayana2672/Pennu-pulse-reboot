# Room and Hilt ship their own consumer rules. Add app-specific keeps here.

# sherpa-onnx (P14 part B): its native code looks these Kotlin classes up by name and reads their fields. Renaming or stripping
# them breaks voice in release builds only.
-keep class com.k2fsa.sherpa.onnx.** { *; }
