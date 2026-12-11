# R8 rules for the release build.
# Compose, AndroidX and Media3 ship their own consumer rules, so no extra ones are needed here.
# If something stops working after enabling R8, add the needed -keep rules here.

# Media3 FFmpeg decoder (ALAC): the renderer is created via reflection, and native code calls methods by name.
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-dontwarn androidx.media3.decoder.ffmpeg.**

# ONNX Runtime: native code finds Java classes by name
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**
