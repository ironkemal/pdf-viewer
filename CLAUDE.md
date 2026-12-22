# Infinity File (eski adı: Çakı) — Android dosya açıcı

Kişisel kullanım için reklamsız "İsviçre çakısı" dosya uygulaması: PDF (form doldurma, metin kutusu,
elle çizim/imza, resim ekleme), Word (docx), Excel/CSV, metin, resim (kırp/çiz/yazı/döndür/PDF'e çevir),
video/ses, ZIP. Her dosyada: paylaş, yazdır, yeniden adlandır, sil, kopyasını kaydet, başka uygulamayla aç.

- Görünen ad `AppInfo.NAME` ("Infinity File"); paket adı `com.ironkemal.caki` güncellemeler bozulmasın diye değişmedi.
  Simge: `res/drawable/ic_launcher_{bg,fg,mono}.xml` (lacivert degrade, beyaz belge + InfinityMade şerit işareti).
- Marka: uygulama InfinityMade'in (infinitymade.de, ayrı repo `ironkemal/infinitymade-company` — yalnızca okunur,
  oraya değişiklik yapılmaz) ürünü. `ui/Brand.kt`: `BrandSplash` (soğuk açılışta ~1,8 sn, dokununca geçilir),
  `AboutDialog` (ana ekran ⋮ → Hakkında; site + e-posta düğmeli tanıtım kartı), `InfinityMadeLockup`
  ("Infinity" + işaret + "ade"). İşaret `res/drawable/ic_infinitymade_mark.xml`: sitedeki `#im-p` yolu ve
  iplik katmanları birebir (koordinatlar viewBox 120 236 708 502'den kaydırıldı). Şirket bilgileri `AppInfo.COMPANY_*`.
- Yıldızlar: `Favorites.kt` (SharedPreferences, anahtar = dosya yolu ya da content:// adresi); listelerde
  yıldızlılar en üstte, "★ Yıldızlı" kategorisi.
- Son açılanlar: başka uygulamalardan geçici izinle gelen (kalıcı izin verilmeyen) content:// dosyaların
  `filesDir/recent-copies/` altında kopyası tutulur (≤100 MB); izin bitince paylaş/aç bu kopyayla yapılır
  (`Recents.docOf`). Listeden düşen kopyalar silinir.
- Çoklu seçim (`ui/Selection.kt`): satıra basılı tutunca başlar; üstte seçim çubuğu (Tümünü seç, Paylaş →
  `ACTION_SEND_MULTIPLE`, Sil, Yıldızla, Kopyala…/Taşı…, ZIP, resimleri PDF yap, listeden kaldır). Toplu işlemler
  `BulkOps.kt`. Kopyala/Taşı "pano" mantığıyla: Klasörler sekmesine geçer, alttaki "Buraya yapıştır" çubuğu.
  Klasörler: yeni klasör, sıralama, klasör yeniden adlandır/sil/kopya; ZIP'i klasöre çıkar; "Klasörde göster";
  aşağı çekip yenileme. Geri tuşu önce seçimi kapatır.
- Kaydetme hedefi: `ui/SaveAs.kt` (`rememberSaveAs()` → sistem "Farklı kaydet" / ACTION_CREATE_DOCUMENT). Tarama biter
  bitmez doğrudan açılır (vazgeçilirse: Konum seç / Taramalar'a / Sil); PDF/resim özgün dosyaya yazılamazsa ve "Kopya olarak / PDF'e dönüştür"de hedef sorulur.
- Varsayılan uygulama: Android yeni uygulamayı "Birlikte aç"ta öne çıkarmaz, kendini varsayılan da yapamaz.
  `DefaultApps.kt` + `ui/DefaultAppsUi.kt`: ana ekranda kart / ⋮ menü → tür başına durum; varsayılan yoksa
  `cacheDir/default-probe/` altındaki boş deneme dosyasını ACTION_VIEW ile açıp sistem penceresinde "Her zaman"
  seçtirir (ViewerActivity deneme dosyasını göstermez, sonucu toast'lar); başka uygulama varsayılansa onun
  "Varsayılan olarak aç" ayarını açar.
- PDF araçları (`pdf/`): `PdfCore.kt` (PDFBox — pdfbox-android 2.0.27: organize/merge, splitEach, sayfa numarası,
  filigran, şifre koy/kaldır, metin katmanı, metin çıkarma; döndürülmüş sayfalar `drawUpright` ile), `PdfAndroid.kt`
  (PDFBoxResourceLoader.init, küçültme = resimleri JPEG'e yeniden sıkıştırma, PdfRenderer ile JPG'ye çevirme,
  küçük resim), `Ocr.kt` (ML Kit play-services text-recognition; taranmış sayfalara görünmez metin katmanı),
  `PdfToolsActivity` (araç listesi + sonuç penceresi), `PdfOrganizer` (küçük resim ızgarası). Sonuçlar özgün dosyanın
  yanına "ad (numaralı).pdf" gibi yeni dosya olarak kaydedilir (`PdfFiles.saveNew/saveMany`).
- Çeviri (`translate/`): PDF, Word, metin ve resimde ⋮ → "Google ile çevir" (PDF araçlarında da). `Translate.kt` ML Kit
  `translate` + `language-id`, cihaz içinde; dil paketi (~30 MB) ilk kullanımda sorularak iner, İngilizce dışı çiftler İngilizceden
  geçer. `TextFlow.kt` kırık satırları paragrafa toplar (birim testli), `TranslateSource.kt` metni alır (taranmış sayfada OCR, yalnız
  Latin), `TranslatePdf.kt` sonucu Android metin düzeniyle PDF yapar. Google kuralı: çevirinin yanında değiştirilmemiş
  "powered by Google Translate" logosu (`drawable-*/google_translate_*`), düğme adı "Google ile çevir", garanti reddi metni → kaldırma.
  Test: "Mağaza ekran görüntüleri" workflow'u, `senaryo=ceviri` (`store/translate_test.py`; emülatörde OCR çalışmaz).
- Çöp kutusu (`Trash.kt`, `ui/TrashScreen.kt`): silinenler `<bellek>/.InfinityFile-CopKutusu/<id>/` altına taşınır,
  30 gün sonra açılışta silinir. Yolu bilinmeyen/yazılamayan dosyalar kalıcı silinir. Tüm "Sil"ler `Trash.deleteOrTrash`.
- PDF okuma (`web/caki.js` → `caki.reader`): gece modu (CSS filtre), yer imleri (localStorage, belge parmak izine göre),
  sayfa metni → `CakiAndroid.onPageText` (sesli okuma `viewer/ReadAloud.kt`), tam ekran. Kalınan sayfa pdf.js'in
  ViewHistory'si ile; DİKKAT: görüntüleyici URL'sine `#...` eki koyma, ilk görünümü ezer ve kalınan sayfa açılmaz.
  Kayıtlı imza pdf.js'in kendi özelliği ("İmzayı kaydet"), localStorage'da.
- Diğer: listelerde küçük resim (`ui/Thumbnails.kt`), QR/barkod (`ui/QrScanner.kt`, play-services-code-scanner),
  Word/metin→PDF (`android/print/PdfExporter.java` + `exportWebViewToPdf`), metin düzenleyici (`viewer/TextEditor.kt`),
  depolama temizliği (`StorageScan.kt`, `ui/StorageScreen.kt`), içerikte arama (`ContentSearch.kt`, metin önbelleği
  `cacheDir/textindex`), uygulama kilidi (`AppLock.kt` + `ui/LockGate.kt`, androidx.biometric; aktiviteler
  FragmentActivity), gizli kasa (`Vault.kt`: Keystore AES-GCM, 1 MB'lık parçalar, `filesDir/vault`), ses kaydedici
  (`ui/RecorderScreen.kt`). Uygulama simgesi kısayolları `res/xml/shortcuts.xml` → `MainActivity` aksiyonları.
- Arayüz: Apple tarzı sade tasarım (infinitymade/skills → `premium-arayuz`). Renk/yazı/köşe jetonları
  `ui/Theme.kt` (`App.colors.*`, Material You dinamik renk kapalı, tek vurgu #007AFF), ortak parçalar
  `ui/Components.kt` (GroupedRow, IconTile, SegmentedControl, SearchField, EmptyState, PrimaryButton…).
  Ekran kodunda sabit renk yazma. Web tarafı (`caki.css`, `doc.html`) aynı renkleri kullanır.
  SDK'sız derleme/ekran görüntüsü: skill'deki Compose Desktop yöntemi.
- Marka/reklam alanı kullanıcı tarafından başka oturumda eklenecek.

## Yapı
- `app/src/main/java/com/ironkemal/caki/` — Kotlin + Jetpack Compose
  - `MainActivity` + `ui/HomeScreen.kt`: Dosyalar (MediaStore; kategori sayıları, tüm dosyalarda arama, sıralama)
    / Son açılanlar / Klasörler (dosya gezgini). Sağ alt "Tara" düğmesi.
  - `ui/Scanner.kt` + `Scans.kt`: Google ML Kit Document Scanner (`play-services-mlkit-document-scanner`;
    kenar algılama, köşe düzeltme, filtre, çok sayfa, galeriden ekleme) → PDF → `Documents/Çakı Taramalar`
    (izin yoksa `Download/Çakı Taramalar`). Play hizmetleri yoksa galeriden resim seçip PDF yapma yedeği.
  - `ViewerActivity`: VIEW/EDIT/SEND intent'leri; türe göre `viewer/*Viewer.kt`
  - `DocServer.kt`: WebView'a varlıkları ve belgeyi `https://appassets.androidplatform.net/` altında sunar
    (`/assets/...` ve `/doc/<token>/<ad>`); başka host'lara istek engellenir
- `app/src/main/assets/pdfjs/` — pdf.js 5.4.296 legacy dist (kaynak haritaları, örnek PDF ve tr/en-US dışı diller çıkarıldı)
  - `web/caki.js` + `web/caki.css`: uygulama köprüsü (`caki.save(id)`, `caki.isModified()`, `caki.markSaved()`),
    telefon için yeniden stillenmiş araç çubuğu (≤600px'te yakınlaştırma düğmeleri gizli, 360px'e sığar) ve alt
    düzenleme çubuğu `#cakiEditBar` (Geri al / Yinele / Sil / Bitti → pdf.js `editingaction` olayları;
    durum `annotationeditorstateschanged`'den; test için `caki.editState()`)
  - `web/viewer.mjs` yamalı (`CAKI:` yorumlarıyla işaretli; pdf.js güncellenirse yeniden uygula): imza çizim
    penceresi her vuruşu ayrı `<path>`'e yazar, `d`'yi kare başına günceller, birleştirilmiş dokunuş noktalarını
    alır ve `pointercancel`'i işler. `caki.css`'te çizim alanına `touch-action: none` (yoksa Android parmak
    hareketini kaydırma sayıp çizgiyi kesiyordu) ve dar ekranda imza menüsü sola taşmasın diye sabit konum.
  - `web/caki/`: pdf-lib + fontkit + Liberation Sans. Kaydederken WinAnsi dışı karakter (ğ, ş, ı, İ…) varsa
    form alanı ve FreeText görünümleri gömülü fontla yeniden üretilir (yoksa diğer okuyucularda harfler düşüyor).
- `app/src/main/assets/viewers/doc.html` — Word: docx-preview 0.3.7 (+ jszip) ile sayfa sayfa birebir görünüm
  (başarısızsa mammoth düz görünümüne düşer), SheetJS 0.18.5 (xlsx/xls/ods/csv), düz metin
  - Word ayrıntıları: Word'ün sayfa sonu işareti yoksa taşan sayfalar paragraf/tablo satırından bölünür (`paginate`);
    docx-preview'ın belge varsayılan yazı tipini `span`a yazması paragraf stilini eziyordu → `demoteRunDefaults`;
    sayfalar CSS `zoom` ile ekrana sığdırılır. Calibri/Cambria/Times/Arial yerine ölçüsü aynı açık fontlar
    `viewers/fonts/` (Carlito, Caladea, Liberation; Latin+Türkçe alt kümesi woff2).
  - "PDF olarak düzenle" (WebDocViewer, kalem simgesi): `cakiDoc.exportPdf(id)` sayfaları html-to-image ile
    ~200 dpi JPEG'e çevirip pdf-lib ile PDF yapar (metin seçilemez, görüntü birebir), `PdfJsBridge` ile Android'e
    gönderilir → İndirilenler/Infinity File/<ad>.pdf → PDF düzenleyicide açılır. Özgün .docx değişmez.
- PDF dokun-yaz (`caki.js` `setupTapToType`): form alanı olmayan PDF'de, düzenleme kipi kapalıyken boş yere
  dokununca FreeText kipine geçilip orada metin kutusu açılır; var olan kutuya dokunulursa o düzenlenir.
  Bağlantı/form/imza/resim üzerinde ve metin seçiliyken devreye girmez. Test: `caki.tapToType()`.
- Metin kutusu araç çubuğu (`caki.js` `setupTextBar`, Sejda tarzı): seçili FreeText kutusunun üstünde
  Taşı tutamağı / A− / A+ / renk / Sil. Taşıma pdf.js'in `uiManager.setUpDragSession` → `dragSelectedEditors` →
  `endDragSession` akışıyla (geri alınabilir, yazarken de çalışır); uiManager = `pdfViewer._layerProperties
  .annotationEditorUIManager`. Boyut/renk `switchannotationeditorparams` (11/12) ile. Varsayılan yazı 14 pt.
- İmza anahtarı repoda değil: CI `CAKI_KEYSTORE_B64`/`CAKI_KEYSTORE_PASSWORD` gizli değişkenlerini, yoksa
  Actions önbelleğindeki (`caki-signing-v1`) üretilmiş anahtarı kullanır. Önbellek 7 gün kullanılmazsa
  silinir → imza değişir, eski uygulama kaldırılıp yeni APK kurulmalı.

## Ortam notları
- Android SDK bu bulut ortamında YOK; `dl.google.com` engelli (maven.google.com oraya yönleniyor).
  Gradle derlemesi burada çalışmaz → APK GitHub Actions'ta (`.github/workflows/android.yml`) derlenir;
  her derleme `apk-son` etiketli ön sürüme `InfinityFile.apk` olarak yüklenir.
- Kotlin derleme hataları ancak CI logundan görülür: `mcp__github__actions_list` + `get_job_logs (failed_only)`.
- PDFBox kodu burada denenebilir: scratchpad'de küçük bir JVM Gradle projesi (`org.apache.pdfbox:pdfbox:2.0.27`),
  `PdfCore.kt`'yi `sed 's/com\.tom_roush\.pdfbox/org.apache.pdfbox/g'` ile kopyalayıp `gradle run`; API aynı.
  Kotlin derlemesi yerel gradle ile çalışıyor (plugins.gradle.org ve Maven Central açık).
- JS tarafı burada test edilebilir: Playwright ile `https://appassets.androidplatform.net/**` isteklerini
  `page.route` ile `app/src/main/assets`'ten sunup `viewer.html?file=/doc/x/a.pdf` açılır; `window.CakiAndroid`
  `addInitScript` ile taklit edilir. Kaydedilen PDF `pypdfium2` / `pdftoppm` ile çizdirilip kontrol edilir.
- npm (pdfjs-dist, mammoth, xlsx, pdf-lib) ve github.com sürüm indirmeleri açık; cdn.sheetjs.com engelli.
- Yerel JDK 21, Gradle 8.14; proje wrapper'ı Gradle 8.11.1, AGP 8.7.3, Kotlin 2.0.21, CI'da JDK 17.
- pdf.js Web Worker'sız çalışır (`web/caki-worker.mjs` çekirdeği ana iş parçacığına yükler): Android WebView'da
  worker istekleri `shouldInterceptRequest`'e her zaman düşmeyebiliyor; cihazda PDF boş görünüyordu.
  Playwright'ta `window.Worker` sayacıyla "Worker oluşturuldu: 0" doğrulanır.
- Dosya sağlayıcılarından (content://) gelen belgeler önce önbelleğe kopyalanıp oradan sunulur (`rememberServedToken`).
- Yükleme hataları `CakiAndroid.onLoadError` ile ekranda gösterilir; JS konsolu logcat'te `Caki/js` etiketiyle.
- DİKKAT: `.gitignore`'da çıplak `build/` yazma — `assets/pdfjs/build/` (pdf.mjs, pdf.worker.mjs) git'e girmemişti,
  APK'da pdf.js çekirdeği yoktu ve PDF'ler boş görünüyordu. Artık `/build/`, `/app/build/`; CI "APK içeriğini doğrula"
  adımı kritik varlıkları kontrol eder. Yayınlanan APK'yı incelemek: `gh api -H "Accept: application/octet-stream"
  repos/ironkemal/pdf-viewer/releases/assets/<id> > Caki.apk && unzip -l Caki.apk` (`gh release download` GraphQL kullanır, engelli).
- PdfViewer'da bekçi: pdf.js ~12 sn'de başlamazsa (`noapp`) ya da sayfa çizmezse Android `PdfRenderer` ile salt-okunur
  görünüme geçer ve nedeni (WebView sürümü + JS hataları) ekranda yazar.
- Manifestte `*/*` VIEW filtresi kaldırıldı: APK kurulumunda da Çakı öneriliyordu. Açık MIME listesi kullanılıyor.
- İmza anahtarını (keystore + şifre) repoya commit'lemek oturumun güvenlik denetimince engellendi.

## R8 (küçültme)
- Release derlemesi minify + resource shrink; kurallar `app/proguard-rules.pro`. Yansımayla/adla çağrılan yeni kod ya da
  kütüphane eklenince buraya kural yaz. Eşleme dosyası AAB'ye girer (CI denetler); `apk-son` yalnız yayın dalından güncellenir.
- Küçültülmüş derlemeyi sınama: "Mağaza ekran görüntüleri" workflow'u, `variant=release`, `senaryo=r8` (`store/r8_test.py`).
  Emülatör ML Kit modüllerini indiremiyor: tarama, OCR ve QR gerçek telefonda denenir.

## Google Play (2026-12)
- Tüm Play Console cevapları, mağaza metinleri ve yayın akışı: `docs/google-play.md`. Konsolda yayın için ajana verilecek görev: `docs/MASTER-PROMPT.md`.
- Hedef API 36 (AGP 8.11.1, Gradle 8.14.3). CI her derlemede `InfinityFile-1.0.<N>.aab` üretir (`apk-son` sürümü).
- Yükleme anahtarı repoda değil: `CAKI_KEYSTORE_B64` / `CAKI_KEYSTORE_PASSWORD` / `CAKI_KEY_ALIAS` secret'ları (PKCS12, alias `upload`, CN=InfinityMade).
  Secret yoksa CI önbellekteki geçici anahtara düşer ve "imzalı DEĞİL" uyarısı verir → o AAB Play'e yüklenmez.
- Mağaza görselleri `store/`: simge/öne çıkan görsel `make_graphics.py`, örnek belgeler `make_samples.py`, ekran görüntüleri + izin demo videosu
  "Mağaza ekran görüntüleri" workflow'u (`store/shoot.py`, emülatör). Gizlilik sayfası kaynağı `store/infinity-file-gizlilik.html`
  → infinitymade.de (`ironkemal/infinitymade-company`).
- ML Kit Document Scanner birleşik manifeste `INTERNET` ekler ve Google'a tanılama verisi gönderir → Veri güvenliği formunda beyan edildi.

## Yayından önce (zorunlu)
- **Birleştirilmemiş dal kontrolü:** `git fetch --prune && git branch -r --no-merged origin/claude/pdf-file-viewer-app-0is94a`.
  Listede dal varsa Kemal'e söyle ve birleştirmeden yayın/ekran görüntüsü yapma. (Kasım 2026'da ayrı oturumların işleri
  dallarda kaldı; Play'e eski sürüm gitti.)
- Yayın dalı `claude/pdf-file-viewer-app-0is94a`; oturum sonunda iş bu dala birleştirilir.
- Uygulama içi güncelleme uyarısı `AppUpdate.kt` (ana ekran + `ViewerActivity`; Play In-App Updates, IMMEDIATE; yalnız Play'den kurulumda çalışır).

