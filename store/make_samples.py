"""Mağaza ekran görüntüleri için örnek belgeler üretir (store/samples/).
Kurgusal içerik; gerçek kişi/kurum yok. Çalıştırma: python store/make_samples.py"""
import os
from pathlib import Path

from reportlab.lib.pagesizes import A4
from reportlab.lib import colors
from reportlab.pdfgen import canvas
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from PIL import Image, ImageDraw, ImageFilter
import openpyxl
from openpyxl.styles import Font, PatternFill, Alignment
import docx
from docx.shared import Pt, RGBColor

OUT = Path(__file__).parent / "samples"
OUT.mkdir(exist_ok=True)

FONT = Path(__file__).parents[1] / "app/src/main/assets/pdfjs/web/caki/LiberationSans-Regular.ttf"
pdfmetrics.registerFont(TTFont("Lib", str(FONT)))


def pdf_form():
    p = OUT / "Üyelik Başvuru Formu.pdf"
    c = canvas.Canvas(str(p), pagesize=A4)
    w, h = A4
    c.setFillColor(colors.HexColor("#3D5AFE"))
    c.rect(0, h - 90, w, 90, fill=1, stroke=0)
    c.setFillColor(colors.white)
    c.setFont("Lib", 22)
    c.drawString(40, h - 55, "Spor Kulübü Üyelik Başvuru Formu")
    c.setFont("Lib", 11)
    c.drawString(40, h - 75, "Lütfen tüm alanları doldurup imzalayınız.")
    c.setFillColor(colors.black)
    form = c.acroForm
    y = h - 140
    fields = [("Ad Soyad", "Elif Kaya"), ("Doğum tarihi", "14.03.1994"), ("Telefon", "0555 123 45 67"),
              ("E-posta", "elif@example.com"), ("Adres", "Gül Sok. No: 7, Ankara")]
    for label, val in fields:
        c.setFont("Lib", 12)
        c.drawString(40, y + 6, label)
        form.textfield(name="alan%d" % len(fields[:fields.index((label, val))]), x=170, y=y, width=360, height=24, value=val, fontName="Helvetica",
                       fontSize=12, borderColor=colors.HexColor("#9FA8DA"), fillColor=colors.HexColor("#F3F4FF"))
        y -= 44
    c.drawString(40, y + 6, "Üyelik türü")
    for i, t in enumerate(["Aylık", "Yıllık", "Öğrenci"]):
        form.checkbox(name="tur%d" % i, x=170 + i * 110, y=y + 2, size=16, checked=(t == "Yıllık"),
                      borderColor=colors.HexColor("#3D5AFE"))
        c.drawString(192 + i * 110, y + 6, t)
    y -= 60
    c.setFont("Lib", 10)
    c.setFillColor(colors.HexColor("#555555"))
    txt = c.beginText(40, y)
    for line in ["Kulüp kurallarını okudum ve kabul ediyorum. Üyelik ücreti her ayın 5'ine kadar",
                 "ödenir. İptal talebi bir ay önceden yazılı olarak bildirilir."]:
        txt.textLine(line)
    c.drawText(txt)
    y -= 70
    c.setFillColor(colors.black)
    c.setFont("Lib", 12)
    c.drawString(40, y, "İmza:")
    c.setStrokeColor(colors.HexColor("#1A237E"))
    c.setLineWidth(2)
    pth = c.beginPath()
    pth.moveTo(100, y - 5)
    pth.curveTo(130, y + 30, 150, y - 30, 180, y + 5)
    pth.curveTo(200, y + 25, 215, y - 10, 250, y + 8)
    c.drawPath(pth, stroke=1, fill=0)
    c.setStrokeColor(colors.HexColor("#BBBBBB"))
    c.setLineWidth(0.7)
    c.line(95, y - 12, 330, y - 12)
    c.drawString(380, y, "Tarih: 03.12.2026")
    c.showPage()
    c.save()


def pdf_simple(name, title, lines, color="#7B1FA2"):
    c = canvas.Canvas(str(OUT / name), pagesize=A4)
    w, h = A4
    c.setFillColor(colors.HexColor(color))
    c.rect(0, h - 70, w, 70, fill=1, stroke=0)
    c.setFillColor(colors.white)
    c.setFont("Lib", 20)
    c.drawString(40, h - 45, title)
    c.setFillColor(colors.black)
    c.setFont("Lib", 12)
    y = h - 110
    for ln in lines:
        c.drawString(40, y, ln)
        y -= 22
    c.showPage()
    c.save()


def xlsx():
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "Aralık"
    ws.append(["Kalem", "Planlanan (₺)", "Gerçekleşen (₺)", "Fark"])
    rows = [("Kira", 18000, 18000), ("Market", 9000, 9850), ("Faturalar", 3500, 3120), ("Ulaşım", 2500, 2210),
            ("Eğitim", 4000, 4000), ("Sağlık", 1500, 640), ("Eğlence", 2000, 2780), ("Birikim", 6000, 6000)]
    for k, a, b in rows:
        ws.append([k, a, b, b - a])
    ws.append(["Toplam", sum(r[1] for r in rows), sum(r[2] for r in rows), sum(r[2] - r[1] for r in rows)])
    hdr = PatternFill("solid", fgColor="3D5AFE")
    for cell in ws[1]:
        cell.font = Font(bold=True, color="FFFFFF")
        cell.fill = hdr
        cell.alignment = Alignment(horizontal="center")
    for cell in ws[ws.max_row]:
        cell.font = Font(bold=True)
    for col, wd in zip("ABCD", (16, 16, 18, 10)):
        ws.column_dimensions[col].width = wd
    wb.save(OUT / "Ev Bütçesi 2026.xlsx")


def docx_file():
    d = docx.Document()
    t = d.add_heading("Proje Toplantısı Notları", level=1)
    d.add_paragraph("Tarih: 2 Aralık 2026 · Katılımcılar: Ayşe, Mert, Deniz, Can")
    d.add_heading("Gündem", level=2)
    for s in ["Yeni web sitesinin yayın tarihi", "Müşteri geri bildirimleri", "Ocak ayı iş planı"]:
        d.add_paragraph(s, style="List Number")
    d.add_heading("Kararlar", level=2)
    for s in ["Site 15 Aralık'ta yayına alınacak.", "Geri bildirim formu sadeleştirilecek.",
              "Haftalık toplantı salı 10:00'a taşındı."]:
        d.add_paragraph(s, style="List Bullet")
    d.add_heading("Yapılacaklar", level=2)
    tbl = d.add_table(rows=1, cols=3)
    tbl.style = "Light Grid Accent 1"
    for i, h in enumerate(["Görev", "Sorumlu", "Tarih"]):
        tbl.rows[0].cells[i].text = h
    for r in [("Metinleri gözden geçir", "Ayşe", "6 Ara"), ("Görselleri hazırla", "Deniz", "9 Ara"),
              ("Test ve yayın", "Mert", "15 Ara")]:
        cells = tbl.add_row().cells
        for i, v in enumerate(r):
            cells[i].text = v
    d.save(OUT / "Toplantı Notları.docx")


def photo():
    W, H = 1600, 1200
    im = Image.new("RGB", (W, H))
    dr = ImageDraw.Draw(im)
    for y in range(H):  # gün batımı gökyüzü
        t = y / H
        r = int(255 * (1 - t) + 70 * t); g = int(160 * (1 - t) + 60 * t); b = int(90 * (1 - t) + 140 * t)
        dr.line([(0, y), (W, y)], fill=(r, g, b))
    dr.ellipse([W * 0.62, H * 0.30, W * 0.62 + 220, H * 0.30 + 220], fill=(255, 220, 140))
    dr.polygon([(0, H * 0.70), (W * 0.25, H * 0.48), (W * 0.5, H * 0.68), (W * 0.75, H * 0.45), (W, H * 0.66), (W, H), (0, H)],
               fill=(60, 40, 90))
    dr.polygon([(0, H * 0.82), (W * 0.3, H * 0.70), (W * 0.6, H * 0.84), (W, H * 0.74), (W, H), (0, H)], fill=(30, 25, 60))
    for i in range(0, W, 6):  # deniz parıltısı
        dr.line([(i, H * 0.9 + (i % 30)), (i + 3, H * 0.9 + (i % 30))], fill=(255, 200, 150))
    im = im.filter(ImageFilter.GaussianBlur(1.2))
    im.save(OUT / "Tatil 2026.jpg", quality=90)


if __name__ == "__main__":
    pdf_form()
    pdf_simple("Kira Sözleşmesi.pdf", "Konut Kira Sözleşmesi",
               ["Kiraya veren: Örnek Gayrimenkul", "Kiracı: Elif Kaya", "Aylık kira: 18.000 ₺",
                "Başlangıç: 01.01.2027 · Süre: 1 yıl"], "#00897B")
    pdf_simple("Elektrik Faturası Kasım.pdf", "Elektrik Faturası · Kasım 2026",
               ["Tüketim: 212 kWh", "Tutar: 1.184,60 ₺", "Son ödeme: 10.12.2026"], "#F57C00")
    xlsx()
    docx_file()
    photo()
    (OUT / "Alışveriş listesi.txt").write_text("Süt\nYumurta\nEkmek\nZeytin\nPeynir\nDomates\n", encoding="utf-8")
    print("\n".join(sorted(os.listdir(OUT))))
