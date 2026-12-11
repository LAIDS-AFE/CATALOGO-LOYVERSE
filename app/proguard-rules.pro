# Impresora Sunmi (AIDL)
-keep class com.sunmi.peripheral.printer.** { *; }
-keep class woyou.aidlservice.jiuiv5.** { *; }
-dontwarn com.sunmi.**
-dontwarn woyou.**
# ZXing
-keep class com.journeyapps.barcodescanner.** { *; }
-dontwarn com.google.zxing.**
# Librerías antiguas que referencian clases que no existen en Android moderno
-dontwarn android.support.**
-dontwarn javax.annotation.**
-dontwarn org.jetbrains.annotations.**
-ignorewarnings

-keep class com.caverock.androidsvg.** { *; }
-dontwarn com.caverock.androidsvg.**
