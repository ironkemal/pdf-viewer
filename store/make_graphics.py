"""Play simgesi (512x512) ve öne çıkan görsel (1024x500) üretir → store/.
Simge, uygulamanın adaptive icon vektörlerinin (res/drawable/ic_launcher_*.xml) birebir SVG karşılığıdır.
Çalıştırma: python store/make_graphics.py  (playwright + chromium gerekir)"""
from pathlib import Path
from playwright.sync_api import sync_playwright

OUT = Path(__file__).parent

ICON_SVG = """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="{s}" height="{s}">
  <defs>
    <linearGradient id="bg" x1="0" y1="0" x2="108" y2="108" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#3D5AFE"/><stop offset="1" stop-color="#7B1FA2"/></linearGradient>
    <linearGradient id="inf" x1="33" y1="70" x2="75" y2="70" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#FFC400"/><stop offset="1" stop-color="#FF6D00"/></linearGradient>
  </defs>
  <rect width="108" height="108" fill="url(#bg)"/>
  <g transform="translate(54 54) scale(1.22) translate(-54 -52)">
  <path fill="#fff" d="M38,25h24l12,12v38a3.5,3.5 0,0 1,-3.5 3.5h-32.5a3.5,3.5 0,0 1,-3.5 -3.5v-46.5a3.5,3.5 0,0 1,3.5 -3.5z"/>
  <path fill="#C5CAE9" d="M62,25l12,12h-8.5a3.5,3.5 0,0 1,-3.5 -3.5z"/>
  <path fill="#9FA8DA" d="M40.5,41h17a1.5,1.5 0,0 1,0 3h-17a1.5,1.5 0,0 1,0 -3zM40.5,48h27a1.5,1.5 0,0 1,0 3h-27a1.5,1.5 0,0 1,0 -3z"/>
  <path fill="none" stroke="#fff" stroke-width="9.5" stroke-linecap="round" stroke-linejoin="round"
        d="M54,70C48,62 33,62 33,70C33,78 48,78 54,70C60,62 75,62 75,70C75,78 60,78 54,70Z"/>
  <path fill="none" stroke="url(#inf)" stroke-width="5.5" stroke-linecap="round" stroke-linejoin="round"
        d="M54,70C48,62 33,62 33,70C33,78 48,78 54,70C60,62 75,62 75,70C75,78 60,78 54,70Z"/>
  </g>
</svg>"""

FEATURE_HTML = """
<html><head><style>
  body{margin:0;width:1024px;height:500px;overflow:hidden;font-family:'Segoe UI',Roboto,Arial,sans-serif;
       background:linear-gradient(135deg,#3D5AFE 0%,#5b2bd1 55%,#7B1FA2 100%);color:#fff;position:relative}
  .glow{position:absolute;right:-120px;top:-140px;width:560px;height:560px;border-radius:50%;
        background:radial-gradient(circle,rgba(255,196,0,.28),rgba(255,109,0,0) 65%)}
  .icon{position:absolute;left:72px;top:110px;width:280px;height:280px;border-radius:64px;overflow:hidden;
        box-shadow:0 24px 60px rgba(20,0,60,.45)}
  .txt{position:absolute;left:400px;top:118px;right:48px}
  h1{font-size:68px;margin:0 0 14px;font-weight:700;letter-spacing:-1px}
  p{font-size:30px;margin:0 0 26px;line-height:1.3;opacity:.95}
  .chips span{display:inline-block;font-size:21px;padding:8px 16px;margin:0 8px 10px 0;border-radius:22px;
        background:rgba(255,255,255,.16);border:1px solid rgba(255,255,255,.28)}
</style></head><body>
  <div class="glow"></div>
  <div class="icon">{icon}</div>
  <div class="txt">
    <h1>Infinity File</h1>
    <p>PDF doldur, imzala, tara.<br>Word, Excel, resim, video – hepsi tek uygulamada.</p>
    <div class="chips"><span>PDF form</span><span>İmza</span><span>Belge tarama</span><span>Reklamsız</span></div>
  </div>
</body></html>"""


def main():
    with sync_playwright() as p:
        b = p.chromium.launch()
        pg = b.new_page(viewport={"width": 512, "height": 512})
        pg.set_content(f"<html><body style='margin:0'>{ICON_SVG.format(s=512)}</body></html>")
        pg.screenshot(path=str(OUT / "icon-512.png"), clip={"x": 0, "y": 0, "width": 512, "height": 512})
        pg = b.new_page(viewport={"width": 1024, "height": 500})
        pg.set_content(FEATURE_HTML.replace("{icon}", ICON_SVG.format(s=280)))
        pg.screenshot(path=str(OUT / "feature-1024x500.png"), clip={"x": 0, "y": 0, "width": 1024, "height": 500})
        b.close()
    print("ok")


if __name__ == "__main__":
    main()
