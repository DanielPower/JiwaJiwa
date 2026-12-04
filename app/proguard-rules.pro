# R8 rules for the release build. The libraries bring their own (Compose,
# Media3, kotlinx.serialization); the app loads nothing by name, so it needs
# no keep rules of its own. R8's mapping (build/outputs/mapping/release) goes
# into the bundle, and Play uses it to turn crash reports back into names.

# Keep line numbers so crash reports point at the right line.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
