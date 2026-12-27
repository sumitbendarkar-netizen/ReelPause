"""Package the same local UI and model for web, Android and Chrome."""

import base64
import json
import random
import shutil
import zipfile
from hashlib import sha256
from pathlib import Path

base = Path(__file__).resolve().parents[1]
app = base / "build/app"
app.mkdir(exist_ok=True, parents=True)
web = base / "web"
dist = base / "dist"
dist.mkdir(exist_ok=True)
# Generate the foreground pine silhouettes in the landscape.
rng = random.Random(82)
scene = (web / "lake.svg").read_text().replace("xMidYMid slice", "none")
for group, num, left, right, y1, y2, h in [
    ("a", 33, 998, 1180, 200, 135, 48),
    ("b", 27, 565, 699, 186, 200, 42),
    ("c", 29, 475, 732, 182, 264, 106),
    ("d", 28, 1003, 1180, 288, 216, 133),
    ("e", 17, 1037, 1180, 299, 246, 175),
]:
    grove = ""
    for i in range(num):
        t = i / num
        x = left + (right - left) * t
        scale = (
            h
            * rng.uniform(0.25, 1.08)
            * ((1 - t * 0.86) if group in "bc" else (0.23 + t * 0.9))
            / 100
        )
        y = y1 + (y2 - y1) * t + rng.uniform(1, 13)
        grove += f'<use xlink:href="#pine" transform="translate({x:.1f} {y:.1f}) scale({scale:.2f})"/>'
    scene = scene.replace(f'id="grove-{group}"/>', f'id="grove-{group}">{grove}</g>')
(app / "lake.svg").write_text(scene)
for p in web.iterdir():
    if p.name not in ["icons.json", "lake.svg"]:
        shutil.copy(p, app / p.name)
shutil.copy(base / "shared/engine.js", app)
for name, src in [("model", base / "shared/model.json"), ("icons", web / "icons.json")]:
    (app / (name + ".js")).write_text(
        "globalThis."
        + ("MODEL" if name == "model" else name)
        + "="
        + src.read_text()
        + ";\n"
    )


def copy_app(dest):
    dest.mkdir(parents=True, exist_ok=True)
    for p in app.iterdir():
        if p.name != "model.json":
            shutil.copy(p, dest / p.name)


site = base / "site"
copy_app(site)
files = sorted(p.name for p in app.iterdir() if p.name != "model.json")
version = sha256(b"".join((app / name).read_bytes() for name in files)).hexdigest()[:14]
(site / "sw.js").write_text(
    'const NAME="reelpause-'
    + version
    + '", FILES='
    + json.dumps(["./"] + files)
    + """;
self.addEventListener("install",evt=>evt.waitUntil(caches.open(NAME).then(c=>c.addAll(FILES)).then(()=>self.skipWaiting())));
self.addEventListener("activate",evt=>evt.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(k=>k.startsWith("reelpause-")&&k!==NAME).map(k=>caches.delete(k)))).then(()=>clients.claim())));
self.addEventListener("fetch",evt=>{
 if(evt.request.method==="GET"&&evt.request.url.startsWith(self.registration.scope)&&!evt.request.url.match(/\\.(zip|apk|pdf)$/))
 evt.respondWith(caches.open(NAME).then(c=>c.match(evt.request)).then(match=>match||fetch(evt.request)))
});
"""
)
if (base / "extension/manifest.json").exists():
    ext = base / "build/extension"
    copy_app(ext)
    for file in (base / "extension").iterdir():
        shutil.copy(file, ext / file.name)
    with zipfile.ZipFile(
        dist / "ScrollBloom-extension.zip", "w", compression=zipfile.ZIP_DEFLATED
    ) as z:
        for p in sorted(ext.iterdir()):
            z.writestr(
                zipfile.ZipInfo(p.name),
                p.read_bytes(),
                compress_type=zipfile.ZIP_DEFLATED,
            )
for name in ["ScrollBloom.apk", "ScrollBloom-extension.zip"]:
    for src in [base / "downloads" / name, dist / name]:
        if src.is_file():
            shutil.copy(src, site / name)


# Preserve existing direct download links and published guide links.
for name in ["ScrollBloom.apk", "ScrollBloom-extension.zip"]:
    if (site / name).exists():
        shutil.copy(site / name, site / name.replace("ScrollBloom", "ReelPause"))


def data(file, kind):
    return (
        "data:"
        + kind
        + ";base64,"
        + base64.b64encode((app / file).read_bytes()).decode()
    )


html = (
    (app / "index.html")
    .read_text()
    .replace('<link rel="manifest" href="manifest.webmanifest">', "")
)
html = html.replace(
    '<link rel="stylesheet" href="app.css">',
    "<style>" + (app / "app.css").read_text() + "</style>",
)
for file in ["model.js", "icons.js", "engine.js", "app.js"]:
    html = html.replace(
        '<script src="' + file + '"></script>',
        "<script>" + (app / file).read_text() + "</script>",
    )
for f in ["mark.svg", "lake.svg", "icon192.png"]:
    html = html.replace(
        f, data(f, "image/png" if f.endswith("png") else "image/svg+xml")
    )
for name in ["ScrollBloom.apk", "ScrollBloom-extension.zip"]:
    html = html.replace(
        'href="' + name + '"',
        'href="https://sumitbendarkar-netizen.github.io/ReelPause/' + name + '"',
    )
html += (
    "<!--\n"
    + (app / "Geist-LICENSE.txt").read_text()
    + (app / "Lucide-LICENSE.txt").read_text()
    + "-->"
)
(dist / "ScrollBloom.html").write_text(html)
print("Built web, standalone and Android assets", version)
