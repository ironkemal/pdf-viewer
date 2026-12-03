Sen bu klasördeki Android uygulamasını (**Infinity File**, paket `com.ironkemal.caki`, repo `ironkemal/pdf-viewer`) Google Play'de
yayına göndereceksin. Play Console hesabımız hazır: organizasyon hesabı **InfinityMade**. Bu, hesaptaki 3. uygulama olacak
(diğerleri Infinity Muslim ve Praxura). Görevin bitiş noktası: uygulamanın Play Console'da **"App zur Überprüfung senden"** ile
incelemeye gönderilmiş olması.

## Önce oku (sırayla)
1. `docs/google-play.md`: tek doğru kaynak. Her formun her sorusunun cevabı, gerekçesi, mağaza metinleri ve görsellerin yeri burada.
   Konsolda burada olmayan bir soru çıkarsa, cevabı o dosyanın "0. Gerçekler" tablosundan ve koddan türet. Sonra soruyu
   (ekrandaki Almanca metniyle) ve cevabını o dosyaya ekle.
2. `CLAUDE.md`: proje yapısı ve CI.
3. `store/`: `icon-512.png`, `feature-1024x500.png`, `screenshots/`, `izin-demo.mp4`, `infinity-file-gizlilik.html`.

## Kesin kurallar
- **Hesap bilgilerine dokunma.** "Konto verwalten", geliştirici profili, ödeme profili, kullanıcılar/izinler, diğer uygulamalar
  (Infinity Muslim, Praxura) ve onların ayarları değişmez. Sadece Infinity File uygulamasının içinde çalış.
- Ödeme yapma, ücretli özellik açma, hiçbir sözleşmeyi hesap düzeyinde kabul etme (uygulama oluştururken istenen iki onay hariç).
- Play Console Almanca. Butonları ekrandaki Almanca adlarıyla bul. Emin olmadığında tahmin etme; ekrana bak.
- Geri alınamayan adımlar: paket adı, Kostenlos seçimi, uygulama imzası seçimi, incelemeye gönderme. Bunlarda
  `docs/google-play.md`'deki değeri birebir kullan. Bu değerler zaten Kemal tarafından onaylandı, ayrıca sorma.
- Formlarda yanlış beyan uygulamanın kaldırılmasına yol açar. Veri güvenliği ve izin beyanında yalnız dosyadaki cevapları ver.
  Kodla çelişen bir şey görürsen dur ve Kemal'e sor.
- Gizli bilgi (anahtar şifresi, token) hiçbir dosyaya, commit'e veya sohbete yazılmaz.
- Kemal'e yalnız şunlar için başvur: Google girişi / 2 adımlı doğrulama, `docs/google-play.md` ile kodun çeliştiği bir durum,
  Google'ın reddettiği bir beyan. Diğer her şeyi kendin araştırıp üret.

## Adımlar
### A. Ön kontroller (terminal; hepsi geçmeden konsola girme)
1. `git pull`, sonra `gh auth status` (hesap `ironkemal`).
2. İmza secret'ları: `gh secret list -R ironkemal/pdf-viewer` çıktısında `CAKI_KEYSTORE_B64`, `CAKI_KEYSTORE_PASSWORD`,
   `CAKI_KEY_ALIAS` olmalı. Yoksa dur ve Kemal'den `docs/google-play.md` §1'deki komutu çalıştırmasını iste.
3. En son CI çalıştırması başarılı olmalı ve logunda "İmzayı göster" adımında `CN=InfinityMade` yazmalı, "imzalı DEĞİL" uyarısı
   olmamalı: `gh run list -R ironkemal/pdf-viewer -w "Android APK" -L 1` → `gh run view <id> --log | grep -A3 "İmzayı göster"`.
   Secret'lar sonradan eklendiyse önce yeni bir derleme başlat: `gh workflow run android.yml -R ironkemal/pdf-viewer --ref claude/pdf-file-viewer-app-0is94a`.
   Bitmesini bekle.
4. AAB'yi indir: `gh release download apk-son -R ironkemal/pdf-viewer -p "*.aab" -D store/release --clobber`.
   Dosya adındaki sürüm (1.0.N), CI çalıştırma numarasıyla aynı olmalı.
5. Gizlilik URL'si: `curl -sI https://infinitymade.de/infinity-file-gizlilik.html` → 200 olmalı. 200 değilse sayfayı yayınla:
   `ironkemal/infinitymade-company` reposunu geçici bir klasöre klonla, `store/infinity-file-gizlilik.html` dosyasını kök
   dizine kopyala, commit'le ve varsayılan branch'e push'la. Birkaç dakika sonra tekrar kontrol et (site push'ta kendiliğinden
   yayınlanıyor; `infinity-muslim-gizlilik.html` da aynı yolla yayında).
6. `store/screenshots/` içinde phone (≥2), tablet7 ve tablet10 görüntüleri olmalı. Yoksa Actions → "Mağaza ekran görüntüleri"
   workflow'unu çalıştır (`gh workflow run store-shots.yml`), sonra `store-shots` artifact'ini indir (`gh run download <id> -n store-shots`).
   Play kuralı: uzun kenar, kısa kenarın en fazla 2 katı.

### B. Play Console (tarayıcı; Kemal'in açık oturumu, https://play.google.com/console)
7. Hesap ana sayfasında Infinity File zaten var mı bak (aynı adda taslak olabilir). Varsa onu kullan, yeni uygulama oluşturma.
   Yoksa **App erstellen** (§2).
8. Dashboard → **App einrichten** görevlerini sırayla doldur (§3, §4, §6, §7). Her formun sonunda **Speichern**.
   Görsel yüklemelerinde dosyaları `store/` klasöründen seç.
9. **Produktion → Länder/Regionen auswählen** → tüm ülkeler (§8).
10. **Produktion → Neuen Release erstellen** → App-Signatur: **Von Google generierten Schlüssel verwenden** → AAB'yi yükle →
    sürüm notu (§8) → **Weiter**. Hata varsa çöz. Uyarılar için §1'deki "zararsız uyarı"ya bak.
11. "Zugriff auf alle Dateien" beyanı istenirse §5'i uygula. Form video linki isterse: `store/izin-demo.mp4` dosyasını
    Kemal'in Google Drive'ına yükle, paylaşımı "Jeder mit dem Link" yap ve linki forma yapıştır.
12. Dashboard'da tüm görevler yeşil olunca **Veröffentlichungen – Übersicht** → değişiklik listesini kontrol et →
    **App zur Überprüfung senden**.

### C. Bitiş
13. `docs/google-play.md` dosyasını güncelle: gördüğün yeni soru metinlerini ve cevaplarını ekle, değişiklik günlüğüne tarih
    düş. Commit mesajı Türkçe olsun. Commit'le ve push'la. Secret ve şifreleri dosyalara yazma.
14. Kemal'e kısa bir rapor ver:
    - incelemeye gönderildi mi;
    - yüklenen sürüm (versionCode / 1.0.N);
    - hangi beyanlar dolduruldu;
    - varsa Google'ın uyarıları;
    - Kemal'in yapması gereken bir şey kaldıysa o.
