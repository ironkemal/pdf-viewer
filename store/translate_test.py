"""Belge çevirisinin emülatör testi: Almanca PDF ve İngilizce Word üretir, uygulamada Türkçeye çevirtir.
Dil paketleri gerçekten indirilir. CI: "Mağaza ekran görüntüleri" workflow'u, senaryo=ceviri.
Çalıştırma: python3 store/translate_test.py <apk>   Çıktı: store/out/ceviri-*.png, logcat.txt"""
import html
import re
import subprocess
import time
import zipfile

from shoot import APK, DL, OUT, PKG, adb, open_file, sh, shot, touch

FAILED = []
LETTER = [
    "Stadt Musterhausen", "Rathausplatz 1", "12345 Musterhausen", "",
    "Sehr geehrte Damen und Herren,", "",
    "hiermit teilen wir Ihnen mit, dass Ihr Antrag auf Wohngeld nach der geltenden Verord-",
    "nung geprüft wurde. Bitte reichen Sie die fehlenden Unterlagen bis spätestens zum",
    "15. Januar 2027 bei uns ein, damit wir über Ihren Antrag entscheiden können.", "",
    "Die monatliche Miete beträgt 650,00 Euro.", "IBAN: DE89 3704 0044 0532 0130 00", "",
    "Mit freundlichen Grüßen", "Ihre Wohngeldstelle",
]


def check(name, ok, note=""):
    print("==", "GEÇTİ" if ok else "KALDI", name, note, flush=True)
    if not ok:
        FAILED.append(name)


def make_pdf(path):
    def esc(s):
        return s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
    def page(lines):
        return ("BT /F1 11 Tf 16 TL 60 780 Td " + " ".join(f"({esc(s)}) Tj T*" for s in lines) + " ET").encode("cp1252")
    streams = [page(LETTER), page(["Zweite Seite: Bitte bringen Sie Ihren Ausweis mit."])]
    objs = [b"<</Type/Catalog/Pages 2 0 R>>", b"<</Type/Pages/Kids[4 0 R 6 0 R]/Count 2>>",
            b"<</Type/Font/Subtype/Type1/BaseFont/Helvetica/Encoding/WinAnsiEncoding>>"]
    for i, st in enumerate(streams):
        objs.append(b"<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Resources<</Font<</F1 3 0 R>>>>/Contents %d 0 R>>" % (5 + 2 * i))
        objs.append(b"<</Length %d>>stream\n%s\nendstream" % (len(st), st))
    data, offsets = b"%PDF-1.4\n", []
    for i, o in enumerate(objs, 1):
        offsets.append(len(data))
        data += b"%d 0 obj%s\nendobj\n" % (i, o)
    xref = len(data)
    data += b"xref\n0 %d\n0000000000 65535 f \n" % (len(objs) + 1) + b"".join(b"%010d 00000 n \n" % o for o in offsets)
    data += b"trailer<</Size %d/Root 1 0 R>>\nstartxref\n%d\n%%%%EOF" % (len(objs) + 1, xref)
    path.write_bytes(data)


def make_docx(path):
    paras = ["Rental agreement", "The tenant must pay the rent on the first day of every month.",
             "The apartment has two rooms and a small kitchen."]
    body = "".join(f"<w:p><w:r><w:t>{p}</w:t></w:r></w:p>" for p in paras)
    with zipfile.ZipFile(path, "w") as z:
        z.writestr("[Content_Types].xml", '<?xml version="1.0"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>')
        z.writestr("_rels/.rels", '<?xml version="1.0"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="r1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>')
        z.writestr("word/document.xml", f'<?xml version="1.0"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>{body}</w:body></w:document>')


def nodes():
    sh("rm", "-f", "/sdcard/ui.xml")
    sh("uiautomator", "dump", "/sdcard/ui.xml")
    xml = subprocess.run(["adb", "exec-out", "cat", "/sdcard/ui.xml"], capture_output=True).stdout.decode("utf-8", "replace")
    out = []
    for n in re.findall(r"<node [^>]*>", xml):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        for v in re.findall(r'(?:text|content-desc)="([^"]+)"', n):
            out.append((html.unescape(v), tuple(map(int, b.groups()))))
    return out


def text():
    return " | ".join(v for v, _ in nodes())


def tap(labels, timeout=30):
    end = time.time() + timeout
    while time.time() < end:
        for v, (x1, y1, x2, y2) in nodes():
            if v in labels:
                touch((x1 + x2) // 2, (y1 + y2) // 2)
                time.sleep(2)
                return True
        time.sleep(1)
    print("!! bulunamadı", labels, text()[:1500], flush=True)
    return False


def wait(done, timeout):
    end, seen = time.time() + timeout, ""
    while time.time() < end:
        seen = text()
        if done(seen):
            return seen
        time.sleep(3)
    print("!! zaman aşımı, ekran:", seen[:2000], flush=True)
    return seen


def translate(name, prefix, download):
    open_file(name, 20)
    tap(["Diğer"])
    shot(f"{prefix}-1-menu")
    check(f"{name}: menüde var", tap(["Google ile çevir"]))
    if download:
        s = wait(lambda t: "İndir ve çevir" in t, 60)
        shot(f"{prefix}-2-dil-paketi")
        check(f"{name}: dil paketi soruluyor", "İndir ve çevir" in s, s[:300])
        tap(["İndir ve çevir"])
    s = wait(lambda t: "PDF olarak kaydet" in t or "Çevrilemedi" in t, 420)
    shot(f"{prefix}-3-sonuc")
    print("SONUÇ:", s, flush=True)
    check(f"{name}: çevrildi", "PDF olarak kaydet" in s and "powered by Google Translate" in s)
    return s


def main():
    sh("settings", "put", "global", "hide_error_dialogs", "1")
    adb("install", "-r", "-g", APK)
    sh("appops", "set", "--uid", PKG, "MANAGE_EXTERNAL_STORAGE", "allow")
    pdf, docx = OUT / "Brief.pdf", OUT / "Agreement.docx"
    make_pdf(pdf)
    make_docx(docx)
    for f in (pdf, docx):
        for _ in range(6):
            if subprocess.run(["adb", "push", str(f), f"{DL}/{f.name}"]).returncode == 0:
                break
            time.sleep(10)

    s = translate("Brief.pdf", "ceviri-pdf", True)
    check("Almanca tanındı, hedef Türkçe", "Almanca" in s and "Türkçe" in s)
    check("içerik Türkçe", "kira" in s.lower() and "Sehr geehrte" not in s)
    check("IBAN bozulmadı", "DE89 3704 0044 0532 0130 00" in s)
    check("ikinci sayfa var", "Sayfa 2" in s)
    tap(["Özgün metin"])
    shot("ceviri-pdf-4-ozgun")
    check("özgün metin; paragraf birleşti", "Verordnung geprüft wurde. Bitte reichen Sie die fehlenden Unterlagen bis spätestens zum 15. Januar" in text())
    tap(["PDF olarak kaydet"])
    time.sleep(6)
    shot("ceviri-pdf-5-kaydet")
    tap(["SAVE", "Save"])
    time.sleep(25)
    shot("ceviri-pdf-6-kaydedildi")
    found = sh("find", "/sdcard/", "-name", "'Brief*rk*e*.pdf'").strip().splitlines()
    check("PDF kaydedildi", bool(found), str(found))
    if found:
        out = OUT / "Brief-ceviri.pdf"
        subprocess.run(["adb", "pull", found[0], str(out)], check=True)
        from pypdf import PdfReader
        t = " ".join(p.extract_text() or "" for p in PdfReader(str(out)).pages)
        print("PDF METNİ:", t, flush=True)
        check("PDF'te çeviri var", "kira" in t.lower())

    s = translate("Agreement.docx", "ceviri-word", False)
    check("İngilizce tanındı, paket yeniden istenmedi", "İngilizce" in s)
    check("Word içeriği Türkçe", "kira" in s.lower())


try:
    main()
finally:
    with open(OUT / "logcat.txt", "wb") as f:
        subprocess.run(["adb", "logcat", "-d", "-t", "4000"], stdout=f)
if FAILED:
    raise SystemExit("KALANLAR: " + ", ".join(FAILED))
