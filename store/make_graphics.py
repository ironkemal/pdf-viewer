"""Play simgesi (512x512) ve öne çıkan görsel (1024x500) üretir → store/.
Simge, uygulamanın adaptive icon vektörlerinin (res/drawable/ic_launcher_*.xml) birebir SVG karşılığıdır.
Çalıştırma: python store/make_graphics.py  (playwright + chromium gerekir)"""
from pathlib import Path
from playwright.sync_api import sync_playwright

OUT = Path(__file__).parent

P = ("M230,302 L520,527 C590,581 618,672 690,672 C738,672 761,642 761,600 L761,330 Q761,302 718,302 "
     "L428,527 C358,581 330,672 258,672 C210,672 187,642 187,600 L187,330 Q187,302 230,302 Z")

ICON_SVG = """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="{s}" height="{s}">
  <defs>
    <linearGradient id="bg" x1="0" y1="0" x2="108" y2="108" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#1A2B78"/><stop offset="1" stop-color="#070B1F"/></linearGradient>
    <radialGradient id="glow" cx="54" cy="70" r="40" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#2F7FE6" stop-opacity=".45"/><stop offset="1" stop-color="#2F7FE6" stop-opacity="0"/></radialGradient>
    <linearGradient id="g1" x1="130" y1="0" x2="820" y2="0" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#2B4FD8"/><stop offset=".55" stop-color="#22A6E0"/><stop offset="1" stop-color="#3FD08A"/></linearGradient>
    <linearGradient id="d" x1="130" y1="0" x2="820" y2="0" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#0D1A52"/><stop offset=".55" stop-color="#0B2556"/><stop offset="1" stop-color="#0A3340"/></linearGradient>
    <linearGradient id="g3" x1="130" y1="0" x2="820" y2="0" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#4AA8FF"/><stop offset=".6" stop-color="#2AD4C8"/><stop offset="1" stop-color="#8EF06A"/></linearGradient>
    <clipPath id="gap"><rect x="100" y="200" width="760" height="268"/><rect x="100" y="492" width="760" height="268"/></clipPath>
  </defs>
  <rect width="108" height="108" fill="url(#bg)"/>
  <rect width="108" height="108" fill="url(#glow)"/>
  <g transform="translate(54 54) scale(1.2) translate(-54 -55.5)">
    <path fill="#fff" d="M39,24h22l12,12v32a3.5,3.5 0,0 1,-3.5 3.5h-30.5a3.5,3.5 0,0 1,-3.5 -3.5v-40.5a3.5,3.5 0,0 1,3.5 -3.5z"/>
    <path fill="#B9C6F2" d="M61,24l12,12h-8.5a3.5,3.5 0,0 1,-3.5 -3.5z"/>
    <path fill="#A9B4DC" d="M41.5,39h15a1.5,1.5 0,0 1,0 3h-15a1.5,1.5 0,0 1,0 -3zM41.5,46h25a1.5,1.5 0,0 1,0 3h-25a1.5,1.5 0,0 1,0 -3z"/>
    <g transform="translate(31 54) scale(0.065) translate(-120 -236)" fill="none" stroke-linejoin="round">
      <path d="__P__" stroke="#101C5C" stroke-width="150"/>
      <g clip-path="url(#gap)">
        <path d="__P__" stroke="url(#g1)" stroke-width="104"/>
        <path d="__P__" stroke="url(#d)" stroke-width="56"/>
        <path d="__P__" stroke="url(#g3)" stroke-width="40"/>
      </g>
    </g>
  </g>
</svg>""".replace("__P__", P)

FEATURE_HTML = """
<html><head><style>
  body{margin:0;width:1024px;height:500px;overflow:hidden;font-family:'Segoe UI',Roboto,Arial,sans-serif;
       background:linear-gradient(135deg,#1A2B78 0%,#0F1950 55%,#070B1F 100%);color:#fff;position:relative}
  .glow{position:absolute;right:-120px;top:-140px;width:560px;height:560px;border-radius:50%;
        background:radial-gradient(circle,rgba(47,127,230,.45),rgba(47,127,230,0) 65%)}
  .icon{position:absolute;left:72px;top:110px;width:280px;height:280px;border-radius:64px;overflow:hidden;
        box-shadow:0 24px 60px rgba(0,0,0,.5)}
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
    <div class="chips"><span>PDF form</span><span>İmza</span><span>Belge tarama</span><span>PDF araçları</span><span>Reklamsız</span></div>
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
