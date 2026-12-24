# AndroidX libraries ship their own consumer rules. Add app-specific keeps here.
# The search engine's native side looks its Java classes up by name.
-keep class ai.onnxruntime.** { *; }
# The realtime client binds generated native callbacks by name.
-keep class dev.convex.android.** { *; }
-keep class com.sun.jna.** { *; }
