# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in C:\Users\BiuBiu\AppData\Local\Android\Sdk/tools/proguard/proguard-android.txt
# You can edit the include path and order by changing the proguardFiles
# directive in build.gradle.kts.

-keepattributes *Annotation*
-dontwarn java.awt.**

# Crash traces stay readable.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
