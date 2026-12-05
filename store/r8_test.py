"""R8 ile küçültülmüş derlemenin emülatör duman testi: yansıma/köprü kullanan akışları gerçekten çalıştırır
ve üretilen dosyaları denetler. CI: "Mağaza ekran görüntüleri" workflow'u, senaryo=r8.
Çalıştırma: python3 store/r8_test.py <apk>   Çıktı: store/out/r8-*.png, rapor.txt, logcat.txt"""
import html
import re
import subprocess
import time

import shoot  # aynı klasör; APK yolunu sys.argv[1]'den okur
from shoot import APK, DL, OUT, PKG, ROOT, adb, q, sh, shot, touch

RESULTS = []  # (ad, True/False/None, açıklama); None = ortama bağlı, bilgi amaçlı
PULL = OUT / "dosyalar"


def check(name, ok, note=""):
    RESULTS.append((name, ok, note))
    mark = {True: "GEÇTİ", False: "KALDI", None: "BİLGİ"}[ok]
    print(f"== {mark}: {name} {note}", flush=True)


def dump():
    sh("rm", "-f", "/sdcard/ui.xml")
    sh("uiautomator", "dump", "/sdcard/ui.xml")
    return subprocess.run(["adb", "exec-out", "cat", "/sdcard/ui.xml"], capture_output=True).stdout.decode("utf-8", "replace")


def find(label, xml):
    """text ya da content-desc'i [label] olan düğümün merkezi."""
    for node in re.findall(r"<node [^>]*>", xml):
        values = [html.unescape(v) for v in re.findall(r'(?:text|content-desc)="([^"]*)"', node)]
        if label in values:
            x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
            if x2 > x1 and y2 > y1:
                return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def tap(label, timeout=20, scroll=False):
    end = time.time() + timeout
    while time.time() < end:
        xy = find(label, dump())
        if xy:
            touch(*xy)
            time.sleep(1.5)
            return True
        if scroll:
            sh("input", "swipe", "540", "1500", "540", "700", "300")
        time.sleep(1)
    print(f"!! bulunamadı: {label}", flush=True)
    return False


def screen_text():
    return " | ".join(html.unescape(v) for v in re.findall(r'(?:text|content-desc)="([^"]+)"', dump()))


def wait_text(needle, timeout=25):
    end = time.time() + timeout
    seen = ""
    while time.time() < end:
        seen = screen_text()
        if needle in seen:
            return True
        time.sleep(2)
    print("ekrandaki metin:", seen[:1500], flush=True)
    return False


def exists(path):
    return subprocess.run(["adb", "shell", "test", "-e", q(path)]).returncode == 0


def wait_file(path, timeout=60):
    end = time.time() + timeout
    while time.time() < end:
        if exists(path):
            time.sleep(2)
            return True
        time.sleep(2)
    return False


def pull(path):
    PULL.mkdir(exist_ok=True)
    target = PULL / path.rsplit("/", 1)[1]
    subprocess.run(["adb", "pull", path, str(target)], check=True)
    return target


def reader(path, password=None):
    from pypdf import PdfReader
    r = PdfReader(str(pull(path)))
    if password:
        r.decrypt(password)
    return r


def text_of(r):
    return " ".join(p.extract_text() or "" for p in r.pages)


def step(fn):
    """Bir senaryo patlarsa diğerleri yine çalışsın."""
    try:
        fn()
    except Exception as e:  # noqa: BLE001
        shot(f"r8-hata-{fn.__name__}")
        check(fn.__name__, False, repr(e))


def open_file(name, wait=8, folder=DL):
    sh("am", "force-stop", PKG)
    sh("am", "start", "-W", "-n", f"{PKG}/.ViewerActivity", "--es", f"{PKG}.PATH", q(f"{folder}/{name}"))
    time.sleep(wait)


def pdf_form():
    name = "Üyelik Başvuru Formu.pdf"
    open_file(name, 25)
    shot("r8-01-pdf-form")
    check("PDF görüntüleyici pdf.js ile açıldı", "Basit görünüm" not in screen_text())
    if not tap("Elif Kaya"):
        check("PDF form alanı", False, "alan bulunamadı")
        return
    sh("input", "keyevent", "KEYCODE_MOVE_END")
    sh("input", "text", "R8TEST")
    time.sleep(2)
    shot("r8-02-pdf-dolduruldu")
    check("PDF kaydet düğmesi", tap("Kaydet"))
    time.sleep(8)
    shot("r8-03-pdf-kaydedildi")
    values = [str(f.get("/V", "")) for f in (reader(f"{DL}/{name}").get_fields() or {}).values()]
    check("PDF form doldur + kaydet (JavascriptInterface köprüsü)", any("R8TEST" in v for v in values), str(values[:3]))


def word():
    open_file("Toplantı Notları.docx", 10)
    shot("r8-04-word")
    check("Word görünümü (metin)", wait_text("Toplant") or None, "ekran görüntüsünden doğrula")
    tap("PDF olarak düzenle")
    made = wait_file(f"{DL}/Infinity File/Toplantı Notları.pdf", 90)
    time.sleep(8)
    shot("r8-05-word-pdf-duzenle")
    check("Word → PDF olarak düzenle (CakiAndroid köprüsü)", made)

    open_file("Toplantı Notları.docx", 10)
    tap("Diğer")
    tap("PDF olarak kaydet")
    for i in range(3):  # hata bildirimi (toast) kısa sürer
        shot(f"r8-06a-word-pdf-kaydet-{i}")
        time.sleep(1)
    made = wait_file(f"{DL}/Toplantı Notları.pdf", 60)
    sh("ls", "-lR", q(DL), q(f"/sdcard/Android/data/{PKG}"))
    time.sleep(6)
    shot("r8-06-word-pdf-kaydet")
    ok = made and "Toplant" in text_of(reader(f"{DL}/Toplantı Notları.pdf"))
    check("Word → PDF olarak kaydet (android.print.PdfExporter)", ok)


def others():
    open_file("Ev Bütçesi 2026.xlsx")
    shot("r8-07-excel")
    check("Excel görünümü (metin)", wait_text("Market") or None, "ekran görüntüsünden doğrula")
    open_file("Tatil 2026.jpg", 5)
    shot("r8-08-resim")


def tools(name, label, wait_scroll=True, password=None):
    """Görüntüleyiciden PDF araçlarını açıp [label] aracına dokunur."""
    open_file(name, 10)
    tap("Diğer")
    tap("PDF araçları", scroll=True)
    time.sleep(3)
    if password:
        tap("Şifre")
        sh("input", "text", password)
        tap("Tamam")
        time.sleep(4)
    ok = tap(label, scroll=wait_scroll)
    if not ok:
        shot("r8-hata-arac")
    return ok


def pdf_tools():
    base, src = "Kira Sözleşmesi", "Kira Sözleşmesi.pdf"
    open_file(src, 10)
    tap("Diğer")
    tap("PDF araçları", scroll=True)
    time.sleep(3)
    shot("r8-09-pdf-araclari")

    tools(src, "Sayfa numarası ekle")
    tap("Ekle")
    out = f"{DL}/{base} (numaralı).pdf"
    ok = wait_file(out) and "1 / 1" in text_of(reader(out))
    shot("r8-10-sayfa-numarasi")
    check("Sayfa numarası (PDFBox + gömülü font)", ok)

    tools(src, "Filigran ekle")
    tap("Tamam")
    out = f"{DL}/{base} (filigranlı).pdf"
    ok = wait_file(out) and "KOPYA" in text_of(reader(out))
    check("Filigran", ok)

    tools(src, "Metni çıkar")
    time.sleep(3)
    shot("r8-11-metin")
    check("Metin çıkarma", wait_text("Elif Kaya") or None, "ekran görüntüsünden doğrula (r8-11)")

    tools(src, "Resimlere çevir (JPG)")
    check("Resimlere çevirme", wait_file(f"{DL}/{base} (resimler)"))

    tools(src, "Sayfaları düzenle")
    time.sleep(5)
    shot("r8-12-sayfa-duzenleyici")

    tools(src, "Şifre koy")
    tap("Şifre")
    sh("input", "text", "gizli1234")
    time.sleep(1)
    tap("Şifre (tekrar)")
    sh("input", "text", "gizli1234")
    time.sleep(1)
    tap("Tamam")
    locked = f"{DL}/{base} (şifreli).pdf"
    made = wait_file(locked)
    shot("r8-13-sifrele")
    ok = made
    if made:
        r = reader(locked)
        ok = r.is_encrypted and bool(r.decrypt("gizli1234"))
    check("Şifre koyma (PDFBox güvenlik işleyicisi)", ok)

    if made:
        tools(f"{base} (şifreli).pdf", "Şifreyi kaldır", password="gizli1234")
        out = f"{DL}/{base} (şifreli) (şifresiz).pdf"
        ok = wait_file(out) and not reader(out).is_encrypted
        shot("r8-14-sifre-kaldir")
        check("Şifreli PDF açma + şifre kaldırma", ok)


def ocr():
    tools("Taranmis.pdf", "Metni tanı (taranmış PDF)")
    out = f"{DL}/Taranmis (aranabilir).pdf"
    made = wait_file(out, 90)
    shot("r8-15-ocr")
    if made:
        found = text_of(reader(out))
        check("OCR (ML Kit)", "FATURA" in found.upper(), found[:80])
    else:
        check("OCR (ML Kit)", None, "çıktı yok; model emülatöre inmemiş olabilir: " + screen_text()[:200])


def scan_and_qr():
    sh("am", "force-stop", PKG)
    sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity")
    time.sleep(6)
    shot("r8-16-ana-ekran")
    touch(900, 1736)  # sağ alttaki "Tara" düğmesi (1080x1920)
    for i in range(3):
        time.sleep(2)
        shot(f"r8-17a-tarama-{i}")
    time.sleep(60)  # ilk kullanımda Play hizmetleri modülü iner
    shot("r8-17-tarama-giris")
    top = sh("dumpsys", "activity", "activities")
    resumed = " ".join(l.strip() for l in top.splitlines() if "ResumedActivity" in l)[:200]
    check("Tarama girişi", None, f"{resumed} || {screen_text()[:200]}")

    sh("am", "force-stop", PKG)
    sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity", "-a", f"{PKG}.QR")
    time.sleep(20)
    shot("r8-18-qr-giris")
    check("QR girişi", None, screen_text()[:200])


def make_scanned_pdf():
    from PIL import Image, ImageDraw, ImageFont
    im = Image.new("RGB", (1240, 1754), "white")
    font = ImageFont.truetype(str(ROOT.parent / "app/src/main/assets/pdfjs/web/caki/LiberationSans-Regular.ttf"), 90)
    ImageDraw.Draw(im).text((100, 200), "ELEKTRIK FATURA\nTOPLAM 1184", font=font, fill="black", spacing=40)
    path = OUT / "Taranmis.pdf"
    im.save(path, resolution=150)
    return path


def logcat():
    log = subprocess.run(["adb", "logcat", "-d"], capture_output=True).stdout.decode("utf-8", "replace")
    (OUT / "logcat.txt").write_text(log, encoding="utf-8")
    lines = log.splitlines()
    bad = []
    for i, line in enumerate(lines):
        block = "\n".join(lines[i:i + 12])
        if "FATAL EXCEPTION" in line and PKG in block:
            bad.append(block)
        elif re.search(r"(ClassNotFoundException|NoSuchMethod(Error|Exception)|NoSuchField(Error|Exception))", line) \
                and re.search(r"ironkemal|tom_roush|bouncycastle|android\.print", line):
            bad.append(line)
    check("logcat: çökme / eksik sınıf yok", not bad, "\n".join(bad[:5]))


def main():
    shoot.REC = None
    sh("settings", "put", "global", "hide_error_dialogs", "1")
    adb("install", "-r", "-g", APK)
    sh("appops", "set", "--uid", PKG, "MANAGE_EXTERNAL_STORAGE", "allow")
    files = sorted((ROOT / "samples").iterdir()) + [make_scanned_pdf()]
    for f in files:
        for _ in range(6):
            if subprocess.run(["adb", "push", str(f), f"{DL}/{f.name}"]).returncode == 0:
                break
            time.sleep(10)
        else:
            raise SystemExit(f"kopyalanamadı: {f.name}")
    sh("content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary")
    time.sleep(5)
    adb("logcat", "-G", "16M")
    adb("logcat", "-c")
    shoot.set_screen("1080x1920", "420")

    for fn in (pdf_form, word, others, pdf_tools, ocr, scan_and_qr):
        step(fn)
    logcat()

    report = "\n".join(f"{ {True: 'GEÇTİ', False: 'KALDI', None: 'BİLGİ'}[ok]}  {n}  {note}" for n, ok, note in RESULTS)
    (OUT / "rapor.txt").write_text(report + "\n", encoding="utf-8")
    print(report)
    failed = [n for n, ok, _ in RESULTS if ok is False]
    if failed:
        raise SystemExit("KALAN: " + ", ".join(failed))


if __name__ == "__main__":
    main()
