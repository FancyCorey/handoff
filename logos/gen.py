"""Generates Handoff logo iterations (logo-designer skill, phase 3).
Every iteration keeps the original drawing from tools/IconGen.java and changes only what its note says.
108-unit grid = Android adaptive-icon grid."""
import pathlib

here = pathlib.Path(__file__).parent
it = here / "iterations"
it.mkdir(exist_ok=True)


def glyph(arrow, right, *, right_dy=0.0, sw=8.0, head_sw=4.5):
    """Original geometry. right_dy moves the right half down (6 = cups level with the left)."""
    d = right_dy
    return f"""  <g id="icon">
    <g id="arrow-half" fill="{arrow}">
      <path d="M28 61.5 A22 22 0 0 1 52.5 39.64" fill="none" stroke="{arrow}" stroke-width="{sw}" stroke-linecap="round"/>
      <path d="M28 57.5 a6 6 0 0 1 6 6 v8 a6 6 0 0 1 -12 0 v-8 a6 6 0 0 1 6 -6 z"/>
      <path d="M59.96 38.76 L49.15 49.13 L50.09 39.44 L47.82 29.98 Z" stroke="{arrow}" stroke-width="{head_sw}" stroke-linejoin="round"/>
    </g>
    <g id="right-half" fill="{right}" transform="translate(0 {d})">
      <path d="M69.66 36.84 A22 22 0 0 1 80 55.5" fill="none" stroke="{right}" stroke-width="{sw}" stroke-linecap="round"/>
      <path d="M80 51.5 a6 6 0 0 1 6 6 v8 a6 6 0 0 1 -12 0 v-8 a6 6 0 0 1 6 -6 z"/>
    </g>
  </g>"""


def svg(bg, body, *, scale=1.0, dy=0.0, note=""):
    if isinstance(bg, tuple):
        defs = f'<defs><linearGradient id="bg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{bg[0]}"/><stop offset="1" stop-color="{bg[1]}"/></linearGradient></defs>\n  '
        fill = "url(#bg)"
    else:
        defs, fill = "", bg
    t = f"translate(54 54) scale({scale}) translate(-54 {-54 + dy})"
    return f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">
  <!-- {note} -->
  {defs}<rect id="plate" width="108" height="108" rx="24" fill="{fill}"/>
  <g transform="{t}">
{body}
  </g>
</svg>
"""


INDIGO = ("#4F46E5", "#312E81")
TEAL = ("#2B6676", "#173C46")
C = dict(right_dy=6.0, sw=9.0, head_sw=5.0)  # cleanup used from iteration 3 on
UP = -1.5  # glyph box is y 29..77.5, so lift it 1.5 to centre on the plate

iters = {
    2: svg(INDIGO, glyph("#A5B4FC", "#FFFFFF"), scale=1.12, dy=UP,
           note="Your drawing, untouched, just bigger and centred. On phones today it is shrunk to 66%, so it looks small next to other apps."),
    3: svg(INDIGO, glyph("#A5B4FC", "#FFFFFF", **C), scale=1.12, dy=UP,
           note="Iteration 2 plus: ear cups level with each other, band and arrow a touch heavier so they hold up at 16 px."),
    4: svg("#4338CA", glyph("#A5B4FC", "#FFFFFF", **C), scale=1.12, dy=UP,
           note="Iteration 3 on a flat background instead of the gradient."),
    5: svg(TEAL, glyph("#9ED2DE", "#FFFFFF", **C), scale=1.12, dy=UP,
           note="Iteration 3 in the redesign's teal, light-teal arrow."),
    6: svg(TEAL, glyph("#F2B134", "#FFFFFF", **C), scale=1.12, dy=UP,
           note="Iteration 3 in the redesign's teal, arrow in the app's headphones yellow."),
}
for n, s in iters.items():
    (it / f"iteration-{n}.svg").write_text(s, encoding="utf-8")
(it / "mono.svg").write_text(svg("#D3E3E8", glyph("#1E4A57", "#1E4A57", **C), scale=1.0, dy=UP,
                                 note="Android themed icon check"), encoding="utf-8")
print("ok")
