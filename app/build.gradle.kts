plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ironkemal.caki"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ironkemal.caki"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1)
        versionName = "1.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
    }

    // İmza anahtarı repoda tutulmaz; CI ortam değişkenleriyle verir (bkz. .github/workflows/android.yml).
    // Anahtar yoksa debug anahtarıyla imzalanır.
    val keystorePath = System.getenv("CAKI_KEYSTORE")
    signingConfigs {
        if (keystorePath != null && file(keystorePath).exists()) {
            create("caki") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("CAKI_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("CAKI_KEY_ALIAS") ?: "caki"
                keyPassword = System.getenv("CAKI_KEYSTORE_PASSWORD")
            }
        }
    }
    val signing = signingConfigs.findByName("caki") ?: signingConfigs.getByName("debug")

    buildTypes {
        release {
            // R8: küçültme + karıştırma. Eşleme dosyası AAB'ye kendiliğinden girer.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signing
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    androidResources {
        // pdf.js cmap/font dosyaları sıkıştırılmadan da çalışır; .bcmap vb. olduğu gibi kalsın.
        noCompress += listOf("bcmap", "pfb", "wasm", "ttf")
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // BouncyCastle jar'larında ortak dosyalar (PDFBox bağımlılığı)
        resources.excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        resources.excludes += "META-INF/DEPENDENCIES"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.print:print:1.0.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // PDF araçları: birleştir, böl, döndür, sayfa numarası, filigran, şifre, küçült
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // Uygulama kilidi / gizli kasa: parmak izi, yüz, ekran kilidi
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    // Cihaz içi metin tanıma (OCR) ve QR/barkod okuyucu (Google Play hizmetleri; model Play üzerinden iner)
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.0")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    // Belge tarayıcı: kenar algılama, köşe düzeltme, filtreler, çok sayfa, galeriden ekleme (Google Play hizmetleri)
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0-beta1")

    // Cihaz içi belge çevirisi ve dil tanıma (dil paketleri ilk kullanımda iner)
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")

    // Uygulama içi güncelleme uyarısı (Play'de yeni sürüm varsa)
    implementation("com.google.android.play:app-update-ktx:2.1.0")

    testImplementation("junit:junit:4.13.2")
}
