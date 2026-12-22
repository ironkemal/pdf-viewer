# Google Play — Infinity File (`com.ironkemal.caki`)

Play Console'daki her soru için cevabımız ve bir satır gerekçe. Konsol **Almanca**; düğme/menü adları ekrandaki gibi
Almanca yazıldı. Bir soru burada yoksa: aşağıdaki "Gerçekler" bölümünden cevabı türet, sonra buraya ekle (tarih + "görüldü").
Uygulama değişirse (yeni izin, internet, hesap, reklam…) önce bu dosyayı ve gizlilik sayfasını güncelle.

## 0. Gerçekler (cevapların dayanağı — 03.12.2026'da koddan ve derlenen APK'dan doğrulandı)
| Konu | Durum |
|---|---|
| Hesap / giriş | Yok. Her özellik girişsiz çalışır. |
| Reklam | Yok. Reklam SDK'sı yok. `AD_ID` izni yok. |
| Sunucu / internet | Uygulamanın kendi sunucusu yok, kendi kodu internete çıkmaz (WebView'da `appassets.androidplatform.net` dışı istekler engelli). Birleşik manifestte `INTERNET`, `ACCESS_NETWORK_STATE` var: **ML Kit** (belge tarayıcı, metin tanıma, kod okuyucu; Google Play hizmetleri) ve onun `datatransport` telemetrisi getiriyor. Play In-App Updates güncelleme kontrolünü Play uygulaması üzerinden yapar. |
| ML Kit'in Google'a gönderdiği | Google'ın açıklaması (developers.google.com/ml-kit/android-data-disclosure): cihaz bilgisi, paket adı/sürüm, cihaz/kurulum kimlikleri, performans ölçümleri, API ayarları, hata kodları — **tanılama ve kullanım analizi** için; HTTPS ile şifreli; üçüncü taraflara aktarılmaz. Belge görüntülerinin gönderildiğine dair bir ifade yok. **Çeviri** (22.12.2026, çeviri içeren ilk sürümden itibaren): ayrıca seçilen kaynak/hedef dil ve tanınan dil; Firebase remote config + installations kimliği. Dil paketleri Google'dan iner; belge metni gönderilmez. Datensicherheit cevapları (Diagnosedaten, Leistungsdaten, IDs) aynı kalır. |
| Dosyalar | Yalnız cihazda işlenir (pdf.js, mammoth, SheetJS, pdf-lib yerel varlık). Paylaş/yazdır yalnız kullanıcı seçince sistem paylaşım menüsü üzerinden. |
| İzinler | `MANAGE_EXTERNAL_STORAGE` (dosya yöneticisi: listele, klasörde gez, yeniden adlandır, sil, yerine kaydet — **isteğe bağlı**, izinsiz de dosya seçici/başka uygulamadan açma çalışır), `READ_EXTERNAL_STORAGE` (≤API 32), `WRITE_EXTERNAL_STORAGE` (≤API 29), `INTERNET` + `ACCESS_NETWORK_STATE` (ML Kit; çeviri dil paketlerini indirmek), `RECORD_AUDIO` (ses kaydedici; kayıt cihazda kalır → Datensicherheit'te "erhoben" sayılmaz), `USE_BIOMETRIC`/`USE_FINGERPRINT` (uygulama kilidi, kasa). Konum, kamera (tarayıcı ve QR okuyucu Play hizmetlerinin kendi ekranı), kişiler, bildirim, ön plan hizmeti **yok**. (05.12.2026, birleşik APK'dan) |
| Kullanıcı içeriği / iletişim | Yok (kullanıcılar arası paylaşım, sohbet, yorum yok). |
| Hedef API | compileSdk/targetSdk **36** (Ağustos 2026'dan beri zorunlu), minSdk 26. |
| Dil | Uygulama arayüzü yalnız **Türkçe** → mağaza sayfası tr-TR. |
| Yayıncı | Organizasyon hesabı **InfinityMade** (Play Console'da 3. uygulama; Infinity Muslim ve Praxura'dan sonra). Hesap bilgileri değiştirilmez. 12 test kullanıcısı/14 gün şartı yok → doğrudan Produktion. |

## 1. Yayın dosyası (AAB) ve imza
- CI (`.github/workflows/android.yml`) her push'ta `InfinityFile-1.0.<N>.aab` üretir → GitHub sürümü **`apk-son`**
  (Actions artifact'i `InfinityFile-aab` de). İndirme:
  `gh release download apk-son -R ironkemal/pdf-viewer -p "*.aab"` (olmazsa `gh api -H "Accept: application/octet-stream" repos/ironkemal/pdf-viewer/releases/assets/<id> > x.aab`).
- **Yükleme anahtarı**: `C:\Users\Kemal Demir\Documents\InfinityFile-imza\upload.p12` (alias `upload`, şifre aynı klasörde `sifre.txt`).
  GitHub secret'ları `CAKI_KEYSTORE_B64`, `CAKI_KEYSTORE_PASSWORD`, `CAKI_KEY_ALIAS` tanımlı olmalı. Tanımlamak (Kemal, Git Bash'te bir kez):
  ```bash
  cd "/c/Users/Kemal Demir/Documents/InfinityFile-imza"
  base64 -w0 upload.p12 | gh secret set CAKI_KEYSTORE_B64 -R ironkemal/pdf-viewer
  gh secret set CAKI_KEYSTORE_PASSWORD -R ironkemal/pdf-viewer < sifre.txt
  gh secret set CAKI_KEY_ALIAS -R ironkemal/pdf-viewer --body upload
  ```
  PowerShell'de (yukarıdaki Git Bash komutları PowerShell'de kısmen çalışmıyor):
  ```powershell
  [Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\Documents\InfinityFile-imza\upload.p12")) | gh secret set CAKI_KEYSTORE_B64 -R ironkemal/pdf-viewer
  gh secret set CAKI_KEYSTORE_PASSWORD -R ironkemal/pdf-viewer --body (Get-Content "$env:USERPROFILE\Documents\InfinityFile-imza\sifre.txt" -TotalCount 1)
  gh secret set CAKI_KEY_ALIAS -R ironkemal/pdf-viewer --body upload
  ```
  Klasörü KeePassXC'ye de yedekle: kaybolursa Play Console'dan "Uploadschlüssel zurücksetzen" gerekir. Kontrol: CI logunda
  "İmzayı göster" adımında `Owner: CN=InfinityMade, O=InfinityMade, C=DE` yazmalı; "imzalı DEĞİL" uyarısı varsa o AAB **yüklenmez**.
- İlk yüklemede App-Signatur: **Von Google generierten Schlüssel verwenden** (Play App Signing; varsayılan). Anahtar sızarsa
  Play Console'dan yükleme anahtarı sıfırlanabilir.
- `versionCode` = GitHub Actions çalıştırma numarası (her derlemede artar). Aynı versionCode iki kez yüklenemez → yeni push.
- Bilinen zararsız uyarı: "Mit diesem App Bundle ist keine Offenlegungsdatei verknüpft…" (R8 kapalı) → geç.
- İkinci zararsız uyarı (görüldü 04.12.2026): "Dieses App Bundle enthält nativen Code und du hast keine Symbole zum Debuggen hochgeladen" → geç.

## 2. App erstellen (geri alınamaz alanlar ⚠️)
| Alan | Cevap |
|---|---|
| App-Name | `Infinity File` |
| Standardsprache | Türkisch – tr-TR |
| App oder Spiel | App |
| Kostenlos oder kostenpflichtig | Kostenlos ⚠️ (sonradan ücretliye çevrilemez) |
| Paketname (soruluyorsa) | `com.ironkemal.caki` ⚠️ (AAB'deki ile birebir; değişmez) |
| Programmrichtlinien für Entwickler | ✅ |
| Exportbestimmungen der USA | ✅ (yalnız standart HTTPS, kendi şifrelememiz yok) |

## 3. Dashboard → App einrichten (Wichtige Angaben zu den Inhalten)
| Görev | Cevap | Gerekçe |
|---|---|---|
| **Datenschutzerklärung festlegen** | `https://infinitymade.de/infinity-file-gizlilik.html` | Kaynak: `store/infinity-file-gizlilik.html` → `ironkemal/infinitymade-company` köküne. Gönderimden önce URL 200 dönmeli. |
| **Anmeldedaten** (App-Zugriff) | "Alle Funktionen in meiner App sind ohne besonderen Zugriff verfügbar" (giriş gerekmez) | Hesap yok |
| **Anzeigen** | Nein, meine App enthält keine Werbung | |
| **Einstufung des Inhalts** | Kategorie: **Alle anderen App-Typen**; tüm sorular **Nein** (aşağıda) | |
| **Zielgruppe** | 13–15, 16–17, 18+ işaretli; ≤12 işaretsiz. "Für Kinder ansprechend?" → Nein | Genel araç, çocuklara yönelik değil |
| **Datensicherheit** | Bölüm 4 | |
| **Behörden-Apps** | Nein | |
| **Finanzfunktionen** | "Meine App bietet keine Finanzfunktionen" | |
| **Gesundheit** | Keine Gesundheitsfunktionen | |
| **Händlerstatus** | Hesaptaki durum devralınır → "Ja, mein Händlerstatus gilt für diese App" | Praxura'da da böyle |
| Zielgruppe (görüldü 04.12.2026) | ≤12 kutuları pasif; "çocuklara çekici mi" sorusu çıkmadı | |
| Werbe-ID (sorulursa) | Nein | `AD_ID` izni yok |
| Nachrichten-App (sorulursa) | Nein | |

**Einstufung des Inhalts** (IARC) soruları: Heruntergeladene App freigaberelevante Inhalte → Nein · Teilen von
Benutzerinhalten (kommunizieren/Bilder teilen, native Funktion) → **Nein** (sistemin paylaş menüsüyle dosyayı başka uygulamaya
göndermek kullanıcılar arası iletişim değildir) · Online-Inhalte → Nein · Produkte mit Altersbeschränkung → Nein ·
Standort teilen → Nein · digitale Produkte kaufen → Nein · Geldauszahlungen/NFT → Nein · Webbrowser/Suchmaschine → Nein ·
Nachrichten oder Bildung → Nein. E-posta: support@infinitymade.de.

## 4. Datensicherheit
**Schritt 2 – Datenerhebung und Sicherheit**
| Frage | Cevap | Gerekçe |
|---|---|---|
| Werden … erforderliche Nutzerdaten erhoben oder geteilt? | **Ja** | ML Kit SDK'sı tanılama verisi gönderiyor; SDK verisi de beyan edilir |
| Werden alle Nutzerdaten … bei der Übertragung verschlüsselt? | **Ja** | ML Kit: HTTPS |
| Kontoerstellung | **Meine App erlaubt Nutzern nicht, ein Konto zu erstellen** (ekrandaki "kein Konto" seçeneği) | |
| Können sich Nutzer mit Konten anmelden, die außerhalb der App erstellt wurden? (görüldü 04.12.2026) | **Nein** | Hesap yok |
| Löschanfrage (optional) | Boş bırak / Nein | Hesap ve sunucu verisi yok |

**Schritt 3 – Datentypen** (yalnız bunlar ✅, gerisi boş):
- **App-Informationen und -Leistung** → ✅ Diagnosedaten · ✅ Sonstige Leistungsdaten der App (Absturzlogs ❌)
- **Geräte- oder andere IDs** → ✅

**Schritt 4 – Datennutzung** (üç tür için aynı):
| Frage | Cevap |
|---|---|
| Erhoben / geteilt | **Erhoben** (geteilt ❌ — Google, kendi hizmet sağlayıcısı olarak işler; üçüncü tarafa aktarmaz) |
| Sitzungsspezifisch verarbeitet? | Nein |
| Erforderlich oder optional? | **Erforderlich** (kullanıcı kapatamaz) |
| Zweck | **Analysen** (yalnız bu) |

Vorschau → **Speichern**. Gizlilik sayfasının 4. bölümü bununla aynı şeyi söylüyor; biri değişirse öbürü de.

## 5. Berechtigung „Zugriff auf alle Dateien" (MANAGE_EXTERNAL_STORAGE) beyanı
AAB yüklenince sürüm önizlemesinde **hata** çıkar ("Berechtigungen, die nicht erklärt wurden") →
**Sensible App-Berechtigungen aufrufen**. Form (görüldü 04.12.2026; metin alanları **en fazla 500 karakter**):
- **Zugriff auf alle Dateien** (özellik):
  > Infinity File is a file manager and universal document app. Its core feature is browsing all documents on the device: the "Files" tab lists every document by type (PDF, Word, Excel, images, video, audio, ZIP) across all folders, the "Folders" tab is a full folder browser of shared storage, and users can rename, delete, copy and overwrite files in place (e.g. saving a filled-in PDF form back to its original location).
- **Nutzung**: yalnız **Hauptfunktion** (ayrı "Dateimanager" kategorisi sorulmadı).
- **Technischer Grund**:
  > These operations on arbitrary files in any folder cannot be done with MediaStore or the Storage Access Framework without asking the user to pick each file again. The permission is optional: without it, users can still open files via the system file picker or from other apps. No file content ever leaves the device.
- **Videoanleitung** (link, **en fazla 30 sn**): `store/izin-demo-30s.mp4`
  (`ffmpeg -ss 10.2 -i store/izin-demo.mp4 -t 28.8 -an store/izin-demo-30s.mp4`) → info@infinitymade.de Google Drive,
  "Jeder, der über den Link verfügt" / Betrachter:
  https://drive.google.com/file/d/1iha2Sz8teXxsbo7997Dsvoyy8ftPdHiT/view?usp=sharing — **silme/paylaşımı kapatma**
  (inceleme ve sonraki güncellemeler için).
- Reddedilirse: Play'in gerekçesini bu dosyaya yaz; çözüm izni kaldırıp yalnız MediaStore + SAF'a geçmek (kod değişikliği, Kemal'e sor).

## 6. Play Store-Einstellungen (App-Kategorie und Kontaktdaten)
- App oder Spiel: App · Kategorie: **Effizienz** (Almanca konsolda Produktivität'in adı) · Tags: **Effizienz, Tools** (listede dosya/PDF etiketi yok).
- E-Mail: `support@infinitymade.de` · Website: `https://infinitymade.de` · Telefon: boş · Externes Marketing: açık kalabilir.

## 7. Store-Eintrag (tr-TR, Standardmäßiger Store-Eintrag)
- **App-Name (≤30):** `Infinity File: PDF ve Dosyalar`
- **Kurze Beschreibung (≤80):** `PDF doldur, imzala, belge tara; Word, Excel, resim ve videoyu tek yerde aç.`
- **Vollständige Beschreibung (≤4000):**
```
Infinity File, telefonunuzdaki her dosyayı açan, reklamsız ve sade bir dosya uygulamasıdır.

PDF
• Formları doldurun, metin kutusu ekleyin, elle çizin ve imza atın
• PDF'e resim ekleyin; geri al / yinele / sil ile kolayca düzeltin
• Türkçe karakterler (ğ, ş, ı, İ) kaydedilen PDF'de de doğru görünür

Belge tarama
• Kenar algılama, köşe düzeltme, filtreler ve çok sayfalı tarama
• Taramalar doğrudan PDF olarak kaydedilir

Diğer dosyalar
• Word (docx), Excel / CSV / ODS, metin dosyaları
• Resim: kırpma, döndürme, çizim, yazı ekleme ve PDF'e çevirme
• Video ve ses oynatma, ZIP açma, QR / barkod okuma, ses kaydı

PDF araçları
• Birleştirme, ayırma, sayfa sıralama, küçültme, JPG'ye çevirme
• Filigran, sayfa numarası, şifre koyma / kaldırma
• Taranmış sayfalarda metin tanıma (OCR), sesli okuma, gece modu, yer imleri
• Belge çevirisi: Almanca, İngilizce ve 50'den fazla dil. Çeviriyi Google Translate sağlar (cloud.google.com/translate); telefonunuzda yapılır, belgeniz gönderilmez

Dosya yönetimi
• Tüm belgeler türlerine göre listelenir; arama ve sıralama
• Klasörlerde gezinme, yeniden adlandırma, silme, kopyasını kaydetme
• Yıldızlı dosyalar ve son açılanlar
• Çoklu seçim, kopyala / taşı, ZIP yapma, çöp kutusu, depolama temizliği
• Uygulama kilidi ve şifreli gizli kasa
• Her dosyada paylaş, yazdır, başka uygulamayla aç

WhatsApp, e-posta veya dosya yöneticisinden gelen dosyaları da "Infinity File ile aç" diyerek açabilirsiniz.

Gizlilik
Hesap gerekmez, reklam yoktur. Dosyalarınız telefonunuzda işlenir, hiçbir sunucuya gönderilmez.
```
- **App-Symbol:** `store/icon-512.png` (512×512, RGB, ≤1 MB)
- **Vorstellungsgrafik:** `store/feature-1024x500.png`
- **Screenshots für Telefon:** `store/screenshots/phone-*.png` (1080×1920; 8 adet)
- **7"-Tablet:** `store/screenshots/tablet7-*.png` (1200×1920) · **10"-Tablet:** `store/screenshots/tablet10-*.png` (1600×2560)
- Ekran görüntüleri yeniden gerekirse: Actions → **Mağaza ekran görüntüleri** → Run workflow → artifact `store-shots`
  (örnek belgeler kurgusal: `store/make_samples.py`; çekim betiği `store/shoot.py`).
- **Erklärung zu KI-Assets** (görüldü 04.12.2026): **Assets nicht kennzeichnen** — grafikler yerel çizim betiğiyle, ekran görüntüleri gerçek emülatörden.
- Uygulama içinde gizlilik bağlantısı şart: ana ekran ⋮ → "Gizlilik politikası".
- "Übersetzungen mit KI importieren" kullanılmaz (uygulama yalnız Türkçe).

## 8. Yayın
1. **Länder/Regionen auswählen** (Produktion): tüm ülkeler (177 + "Rest der Welt").
2. Produktion → **Neuen Release erstellen** → AAB yükle (veya dahili testtekini "aus Bibliothek") → Release-Name otomatik →
   Versionshinweise (tr-TR, o sürümde değişenler). İlk sürüm sonrası ilk büyük güncelleme:
```
Yeni tasarım ve simge.
• PDF araçları: birleştir, ayır, küçült, şifrele, filigran, OCR
• Çoklu seçim, kopyala/taşı, ZIP, çöp kutusu
• Gizli kasa, uygulama kilidi, QR okuyucu, ses kaydedici
• Daha akıcı imza ve metin kutusu, Word sayfa görünümü
• Yeni sürüm çıkınca açılışta güncelleme uyarısı
```

   Çeviri içeren sürüm için:
```
• Belge çevirisi: PDF, Word, metin ve resimleri Türkçeye ya da 50'den fazla dile çevirin (telefonunuzda, belge gönderilmeden)
• Yeni sürüm uyarısı artık "Birlikte aç" ile açılan dosyalarda da çıkar
```
3. **Release als Vorschau ansehen und bestätigen** → hata yoksa kaydet.
4. **Veröffentlichungen – Übersicht** → **App zur Überprüfung senden** ⚠️ (gönderim geri çekilemez; inceleme genelde birkaç gün,
   yeni uygulamada 7 güne kadar). Verwaltete Veröffentlichung kapalı → onaydan sonra otomatik yayın.

## Değişiklik günlüğü
- 03.12.2026: ilk sürüm (hedef API 36, AAB, yükleme anahtarı, gizlilik sayfası, mağaza görselleri, tüm cevaplar).
- 04.12.2026: **incelemeye gönderildi** — sürüm 31 (1.0.31), 12 değişiklik, 177 ülke + "Rest der Welt", verwaltete
  Veröffentlichung kapalı. Ön kontroller temiz; konsol durumu "Deine Änderungen werden jetzt überprüft". Gönderme
  düğmesi artık "<n> Änderungen zur Überprüfung einreichen" adını taşıyor. Yeni sorular §3, §4, §5, §7'ye işlendi.
  Otomatik koruma (yükleyici kontrolü) ve katalog erişimi varsayılanda bırakıldı. Uygulamaya gizlilik menüsü eklendi.
- 05.12.2026: yalnız telefon + 7" + 10" ekran görüntüleri değiştirildi ve incelemeye gönderildi (3 değişiklik). Çekim Android 16 (API 36)
  emülatöründe; API 34'ün eski WebView'ında PDF araç çubuğu dağılıyordu.
- 05.12.2026: kasımdaki ayrı dallar birleştirildi (4 Kasım kodundan açılıp hiç birleştirilmemişlerdi); yeni izinler, mağaza metni, simge
  ve gizlilik sayfası güncellendi. `filesDir` bulut yedeğinden çıkarıldı.
- 05.12.2026: **1.0.39 incelemeye gönderildi** (7 değişiklik: üretim sürümü tam roll-out, açıklama, simge, öne çıkan görsel,
  telefon 8 + tablet 2+2 görüntü). Görülenler: yeni izin donanımı zorunlu sayılırsa sürüm önizlemesinde "<n> Geräte … nicht mehr
  unterstützt" çıkar → manifestte `uses-feature required="false"`. Taslakta paket değiştirilirse **Release-Name** ilk paketin adında
  kalır (elle düzelt). Zararsız uyarı: "vergrößert die … APK(s) deutlich". Konsolda açık konu: "DEX-Codeoptimierung unter
  Grenzwert" (R8 kapalı; süre Şubat 2027). Telefon görüntüleri asset kütüphanesine tek tek yüklenirse sıra korunur.
- 22.12.2026: **1.0.44 incelemeye gönderildi** (2 değişiklik: üretim sürümü %100, tam açıklama). Belge çevirisi + R8 + "Birlikte aç"ta
  güncelleme uyarısı. Desteklenen cihaz kaybı 0; yeni kurulum 21,2 MB (−4,13). Tek uyarı: debug sembolü (zararsız). Görülenler: mağaza metni
  `…/store-listings/default/edit` (Weiter → Speichern; KI-Assets "nicht kennzeichnen" seçili gelir), üretim `…/tracks/production`.
  Açık: Word "PDF olarak kaydet" emülatörde takılıyor (eski sorun); küçültülmüş sürümde tarama, OCR ve QR gerçek telefonda denenmedi.
- Sürüm sonrası: dahili ad ve versionCode CI çalıştırma numarasıdır; yeni sürümde uygulama açılışta güncelleme ekranını gösterir.

