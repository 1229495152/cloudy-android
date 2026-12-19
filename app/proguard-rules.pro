# Cloudy Android release shrinker rules.
# Keep line numbers for readable crash stack traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Libraries (Compose, Media3, Haze, ZXing) ship their own consumer rules.
# Silence optional-dependency warnings.
-dontwarn org.checkerframework.**
-dontwarn com.google.errorprone.**
-dontwarn javax.media.jai.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
