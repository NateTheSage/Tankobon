import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen
R, F = sys.argv[1], sys.argv[2]
hdr = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Tankobon : the Tankobon mark, three book spines (generated, see docs/tankobon/branding.md) -->\n'
def vec(w, vp, body):
    return hdr + f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="{w}dp"\n    android:height="{w}dp"\n    android:viewportWidth="{vp}"\n    android:viewportHeight="{vp}">\n{body}</vector>\n'
def path(color, d):
    return f'    <path\n        android:fillColor="{color}"\n        android:fillType="evenOdd"\n        android:pathData="{d}" />\n'
open(f"{R}/drawable/ic_app.xml","w").write(vec(24, 24, path("#FFFFFFFF", gen.path_data())))
open(f"{R}/drawable/app_launcher_foreground.xml","w").write(vec(108, 108, path("#FFF3E9D2", gen.path_data(2.5, 24, 24))))
# In-app logo: the launcher icon as a rounded square
bg = '    <path\n        android:fillColor="@color/app_launcher_background"\n        android:pathData="M4.32,0 L19.68,0 A4.32,4.32 0 0 1 24,4.32 L24,19.68 A4.32,4.32 0 0 1 19.68,24 L4.32,24 A4.32,4.32 0 0 1 0,19.68 L0,4.32 A4.32,4.32 0 0 1 4.32,0 Z" />\n'
open(f"{R}/drawable/ic_logo.xml","w").write(vec(192, 24, bg + path("#FFF3E9D2", gen.path_data(0.76, 2.88, 2.88))))
for d, s in (("mdpi",48),("hdpi",72),("xhdpi",96),("xxhdpi",144),("xxxhdpi",192)):
    gen.png(s, pad=0.12).save(f"{R}/mipmap-{d}/app_launcher.png", optimize=True)
    gen.png(s, pad=0.12, round_=True).save(f"{R}/mipmap-{d}/app_launcher_round.png", optimize=True)
os.makedirs(F, exist_ok=True)
gen.png(512, pad=0.12).save(f"{F}/icon.png", optimize=True)
