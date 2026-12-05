# R8 kuralları. AndroidX, Compose, Play hizmetleri / ML Kit ve Play güncelleme kütüphaneleri
# kendi kurallarını getirir; burada yalnızca uygulamaya özgü olanlar var.

# Çökme raporları okunabilsin (Play Console mapping dosyasıyla geri çevirir).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# WebView köprüleri (window.CakiAndroid): JS tarafı metotları adıyla çağırır (caki.js, doc.html).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# android.print paketinde durmak zorunda (paket içi görünürlükteki geri çağrı kurucuları).
-keep class android.print.PdfExporter { *; }
-keep class android.print.PdfExporter$* { *; }

# PDFBox: şifreleme işleyicilerinin kurucuları yansımayla çağrılır.
-keepclassmembers class * extends com.tom_roush.pdfbox.pdmodel.encryption.SecurityHandler {
    <init>(...);
}
# BouncyCastle sağlayıcısı özet ve şifre algoritmalarını sınıf adıyla (metinden) yükler.
-keep class org.bouncycastle.jcajce.provider.digest.** { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.** { *; }

# İsteğe bağlı bağımlılıklar (Android'de yok / eklenmedi).
-dontwarn com.gemalto.jp2.**
-dontwarn javax.naming.**
