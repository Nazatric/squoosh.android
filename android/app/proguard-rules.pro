# Squoosh Android - keep rules (minimal; R8 defaults cover the rest).
-keep class androidx.exifinterface.** { *; }

# ViewModels are instantiated reflectively by ViewModelProvider.
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>();
}
