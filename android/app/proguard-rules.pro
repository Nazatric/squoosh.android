# Squoosh Android - keep rules (minimal; R8 defaults cover the rest).
-keep class androidx.exifinterface.** { *; }

# ViewModels are instantiated reflectively by ViewModelProvider.
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>();
}

# JPEG XL codec: JNI entry points are resolved by name, plus @Keep on JxlCoder.
-keep class com.awxkee.jxlcoder.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
