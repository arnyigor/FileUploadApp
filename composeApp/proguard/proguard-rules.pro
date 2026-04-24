# Suppress all warnings - allow proguard to proceed even with unresolved references
-dontwarn **
-ignorewarnings
-dontshrink
-dontoptimize

# Keep all classes
-keep class * { *; }
-keepattributes *Annotation*
-keepattributes Signature
