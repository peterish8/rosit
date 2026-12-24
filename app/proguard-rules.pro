# AndroidX libraries ship their own consumer rules. Add app-specific keeps here.
# The search engine's native side looks its Java classes up by name.
-keep class ai.onnxruntime.** { *; }
# The realtime client binds generated native callbacks by name.
-keep class dev.convex.android.** { *; }
-keep class com.sun.jna.** { *; }
# JNA's optional desktop window helpers refer to AWT, which Android does not ship.
-dontwarn java.awt.Component
-dontwarn java.awt.GraphicsEnvironment
-dontwarn java.awt.HeadlessException
-dontwarn java.awt.Window
