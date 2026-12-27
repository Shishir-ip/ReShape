# ReShape — © Shishir (github.com/Shishir-ip). All rights reserved.
-dontwarn org.bouncycastle.**
-dontwarn org.apache.**
-dontwarn java.awt.**
-dontwarn javax.**
# Optional JPEG2000 codec not bundled with pdfbox-android; JPX PDFs fall back gracefully.
-dontwarn com.gemalto.jp2.**
-keep class org.apache.pdfbox.jbig2.** { *; }
-keep class org.apache.james.mime4j.** { *; }
-keepclassmembers class * extends org.apache.pdfbox.contentstream.PDFStreamEngine { *; }
