# The default Android rules cover the app itself, which reflects on nothing.

# ML Kit Translate finds its parts by name when the app starts, so R8 must keep their constructors.
-keep class com.google.mlkit.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
