# WireGuard: Java-Klassen, die von der nativen Go-Bibliothek (JNI) bzw. untereinander
# per Namen erwartet werden, unverändert lassen. Der Teil ist klein (~200 KB).
-keep class com.wireguard.** { *; }
-keepclasseswithmembernames class * { native <methods>; }

# Hilfreiche Zeilennummern in Absturzberichten behalten
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
