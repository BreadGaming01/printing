# PDFBox-Android
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.apache.**
-dontwarn javax.**
# Room
-keep class com.boardified.printing.data.db.** { *; }
# Keep Kotlin metadata for reflection-free serialization of presets
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
