"""Builds logos/preview.html from the skill's template, plus the favicon strip and Android shape checks."""
import pathlib
import re

here = pathlib.Path(__file__).parent
files = sorted((here / "iterations").glob("iteration-*.svg"), key=lambda p: -int(re.findall(r"\d+", p.stem)[0]))
notes = {}
for p in files:
    m = re.search(r"<!--\s*(.*?)\s*-->", p.read_text(encoding="utf-8"), re.S)
    notes[p.stem] = "Your current logo, unchanged (baseline)." if p.stem == "iteration-1" else (m.group(1) if m else "")

cards = "\n".join(
    f'<div class="card"><div class="card-img"><img src="iterations/{p.name}" alt="{p.stem}"></div>'
    f'<div class="card-label">{p.stem}<div class="note">{notes[p.stem]}</div></div></div>' for p in files)
strip = "\n".join(
    f'<div class="fv"><div class="fl">{p.stem}</div><div class="fr">' +
    "".join(f'<div><img src="iterations/{p.name}" width="{s}" height="{s}"><div class="px">{s}px</div></div>' for s in (64, 32, 16)) +
    "</div></div>" for p in files)
shapes = "\n".join(
    f'<div class="fv"><div class="fl">{p.stem}</div><div class="fr">' +
    "".join(f'<img class="{c}" src="iterations/{p.name}" width="56" height="56">' for c in ("circle", "squircle", "square")) +
    "</div></div>" for p in files)

html = f"""<!DOCTYPE html>
<html lang="en"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Logo Preview — Iterations</title>
<style>
* {{ margin: 0; padding: 0; box-sizing: border-box; }}
body {{ font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; padding: 2rem; transition: background-color .3s, color .3s; }}
body.light {{ background: #f5f5f5; color: #333; }} body.dark {{ background: #1a1a1a; color: #eee; }}
.header {{ display: flex; justify-content: space-between; align-items: center; margin-bottom: 2rem; }}
h1 {{ font-size: 1.5rem; font-weight: 600; }} h2 {{ font-size: 1.1rem; font-weight: 600; margin: 2.2rem 0 1rem; }}
.toggle {{ padding: .5rem 1rem; border: 1px solid currentColor; border-radius: 6px; background: transparent; color: inherit; cursor: pointer; font-size: .875rem; }}
.grid {{ display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 1.5rem; }}
.card {{ border: 1px solid rgba(128,128,128,.3); border-radius: 12px; overflow: hidden; }}
.card-img {{ display: flex; align-items: center; justify-content: center; padding: 2rem; min-height: 240px; }}
body.light .card-img {{ background: #fff; }} body.dark .card-img {{ background: #2a2a2a; }}
.card-img img {{ max-width: 100%; max-height: 200px; }}
.card-label {{ padding: .75rem 1rem; font-size: .875rem; font-weight: 500; border-top: 1px solid rgba(128,128,128,.3); }}
.note {{ font-weight: 400; opacity: .75; margin-top: 4px; font-size: .8rem; line-height: 1.35; }}
body.light .card-label {{ background: #fafafa; }} body.dark .card-label {{ background: #222; }}
.row {{ display: flex; gap: 2rem; flex-wrap: wrap; align-items: end; }}
.fv {{ display: flex; flex-direction: column; align-items: center; gap: .5rem; }}
.fl {{ font-size: .8rem; font-weight: 500; }} .fr {{ display: flex; gap: 1rem; align-items: end; }}
.px {{ font-size: .75rem; opacity: .6; text-align: center; }}
.circle {{ border-radius: 50%; }} .squircle {{ border-radius: 32%; }} .square {{ border-radius: 22%; }}
img.circle, img.squircle {{ object-fit: cover; transform: scale(1.0); }}
</style></head>
<body class="light">
<div class="header"><h1>Logo Preview — Iterations</h1>
<button class="toggle" onclick="document.body.classList.toggle('dark'); document.body.classList.toggle('light'); this.textContent = document.body.classList.contains('dark') ? 'Light' : 'Dark';">Dark</button></div>
<div class="grid">
{cards}
</div>
<h2>Favicon Size Check</h2>
<div class="row">
{strip}
</div>
<h2>Phone icon shapes (circle, squircle, rounded square)</h2>
<div class="row">
{shapes}
</div>
<h2>Android themed icon (one colour)</h2>
<div class="row"><div class="fv"><img class="circle" src="iterations/mono.svg" width="64" height="64"><div class="px">themed</div></div></div>
</body></html>
"""
(here / "preview.html").write_text(html, encoding="utf-8")
print("preview.html written,", len(files), "iterations")
