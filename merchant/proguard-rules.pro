# Keep kotlinx.serialization generated serializers for release builds.
-keepattributes *Annotation*
-keepclassmembers class ** {
    *** Companion;
}
