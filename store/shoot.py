"""Emülatörde mağaza ekran görüntüleri + "Tüm dosyalara erişim" demo videosu çeker.
CI'da (.github/workflows/store-shots.yml) çalışır: python3 store/shoot.py <apk>
Çıktı: store/out/  (phone-*.png, tablet7-*.png, tablet10-*.png, izin-demo.mp4)"""
import re
import subprocess
import sys
import time
from pathlib import Path

PKG = "com.ironkemal.caki"
APK = sys.argv[1]
ROOT = Path(__file__).parent
OUT = ROOT / "out"
OUT.mkdir(exist_ok=True)
DL = "/sdcard/Download"


def sh(*args, check=False):
    print("+ adb shell", " ".join(args), flush=True)
    r = subprocess.run(["adb", "shell", *args], capture_output=True, text=True)
    if r.stdout.strip():
        print(r.stdout.strip()[:500])
    if check and r.returncode:
        raise SystemExit(r.stderr)
    return r.stdout


def adb(*args):
    print("+ adb", " ".join(args), flush=True)
    subprocess.run(["adb", *args], check=True)


def q(s):
    return "'" + s.replace("'", "'\\''") + "'"


def shot(name):
    with open(OUT / f"{name}.png", "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, check=True)
    print("shot", name, flush=True)


def tap_text(text, long=False, timeout=15):
    """uiautomator ile ekrandaki metni bulup dokunur."""
    end = time.time() + timeout
    while time.time() < end:
        sh("uiautomator", "dump", "/sdcard/ui.xml")
        xml = subprocess.run(["adb", "exec-out", "cat", "/sdcard/ui.xml"], capture_output=True).stdout.decode("utf-8", "replace")
        for m in re.finditer(r'<node [^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
            if m.group(1) == text:
                x1, y1, x2, y2 = map(int, m.groups()[1:])
                x, y = (x1 + x2) // 2, (y1 + y2) // 2
                if long:
                    sh("input", "swipe", str(x), str(y), str(x), str(y), "900")
                else:
                    sh("input", "tap", str(x), str(y))
                return True
        time.sleep(1)
    print(f"!! bulunamadı: {text}", flush=True)
    return False


def demo_bar():
    sh("settings", "put", "global", "sysui_demo_allowed", "1")
    for extra in (["-e", "command", "enter"],
                  ["-e", "command", "clock", "-e", "hhmm", "0930"],
                  ["-e", "command", "battery", "-e", "level", "100", "-e", "plugged", "false"],
                  ["-e", "command", "network", "-e", "wifi", "show", "-e", "level", "4"],
                  ["-e", "command", "network", "-e", "mobile", "show", "-e", "level", "4", "-e", "datatype", "none"],
                  ["-e", "command", "notifications", "-e", "visible", "false"]):
        sh("am", "broadcast", "-a", "com.android.systemui.demo", *extra)


def open_home(tab=None):
    sh("am", "force-stop", PKG)
    sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity")
    time.sleep(5)
    if tab:
        tap_text(tab)
        time.sleep(2)


def open_file(name, wait=8):
    sh("am", "force-stop", PKG)
    sh("am", "start", "-W", "-n", f"{PKG}/.ViewerActivity", "--es", f"{PKG}.PATH", q(f"{DL}/{name}"))
    time.sleep(wait)


def set_screen(size=None, density=None):
    sh("wm", "size", size or "reset")
    sh("wm", "density", density or "reset")
    time.sleep(3)


def series(prefix, full=True):
    open_home()
    shot(f"{prefix}-1-dosyalar")
    open_file("Üyelik Başvuru Formu.pdf", 12)
    shot(f"{prefix}-2-pdf-form")
    if not full:
        return
    open_file("Toplantı Notları.docx")
    shot(f"{prefix}-3-word")
    open_file("Ev Bütçesi 2026.xlsx")
    shot(f"{prefix}-4-excel")
    open_file("Tatil 2026.jpg", 5)
    shot(f"{prefix}-5-resim")
    open_home("Klasörler")
    tap_text("Download")
    time.sleep(2)
    shot(f"{prefix}-6-klasorler")


def main():
    adb("install", "-r", "-g", APK)
    sh("appops", "set", "--uid", PKG, "MANAGE_EXTERNAL_STORAGE", "allow")
    # Örnek dosyalar
    for f in sorted((ROOT / "samples").iterdir()):
        adb("push", str(f), f"{DL}/{f.name}")
    sh("content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary")
    time.sleep(5)
    demo_bar()

    # Telefon: Play en-boy oranı en çok 2:1 → 1080x1920 (9:16)
    set_screen("1080x1920", "420")
    demo_bar()
    series("phone")

    # İzin demosu (Play "Tüm dosyalara erişim" beyanı için): izin kartı → izin ver → dosyalar → klasör → yeniden adlandır/sil menüsü
    sh("appops", "set", "--uid", PKG, "MANAGE_EXTERNAL_STORAGE", "default")
    sh("am", "force-stop", PKG)
    rec = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", "60", "--bit-rate", "6000000", "/sdcard/demo.mp4"])
    time.sleep(1)
    sh("am", "start", "-W", "-n", f"{PKG}/.MainActivity")
    time.sleep(4)
    tap_text("İzin ver")
    time.sleep(3)
    # Ayar ekranındaki anahtar (Android sürümüne göre metin farklı olabilir)
    if not tap_text("Allow access to manage all files", timeout=5):
        tap_text("Tüm dosyaları yönetmek için erişime izin ver", timeout=3)
    time.sleep(2)
    sh("input", "keyevent", "KEYCODE_BACK")
    time.sleep(4)
    tap_text("Klasörler")
    time.sleep(2)
    tap_text("Download")
    time.sleep(2)
    tap_text("Kira Sözleşmesi.pdf", long=True)
    time.sleep(3)
    sh("input", "keyevent", "KEYCODE_BACK")
    time.sleep(1)
    tap_text("Kira Sözleşmesi.pdf")
    time.sleep(8)
    rec.terminate()
    sh("pkill", "-INT", "screenrecord")
    time.sleep(3)
    adb("pull", "/sdcard/demo.mp4", str(OUT / "izin-demo.mp4"))
    sh("appops", "set", "--uid", PKG, "MANAGE_EXTERNAL_STORAGE", "allow")

    # 7" tablet ve 10" tablet
    set_screen("1200x1920", "240")
    demo_bar()
    series("tablet7", full=False)
    set_screen("1600x2560", "320")
    demo_bar()
    series("tablet10", full=False)
    set_screen()


if __name__ == "__main__":
    main()
