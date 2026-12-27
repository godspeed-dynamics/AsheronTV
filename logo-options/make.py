"""Draws the logo options as SVG, and overview.png with each one large and at its real size in the hub."""
import math, os, subprocess
from PIL import Image, ImageDraw, ImageFont
B, R, D = "#e3d6d1", "#f5303c", "#8e1420"
def pt(r, a): a = math.radians(a); return 100 + r*math.sin(a), 100 - r*math.cos(a)
def sector(r0, r1, a0, a1, fill):      # degrees clockwise from the top
    big = int(a1-a0 > 180); p = [pt(r1,a0), pt(r1,a1), pt(r0,a1), pt(r0,a0)]; f = lambda q: "%.2f %.2f" % q
    return f'<path fill="{fill}" d="M{f(p[0])}A{r1} {r1} 0 {big} 1 {f(p[1])}L{f(p[2])}A{r0} {r0} 0 {big} 0 {f(p[3])}Z"/>'
P = lambda d, c, x="": f'<path fill="{c}" d="{d}" {x}/>'
SOLID = "M84 24H116L174 174H140L128 142H72L60 174H26ZM100 66L82 116H118Z"
o = {}
o["1-ring-gate"] = ("Ring gate", "The A stands in a broken clock ring",
    sector(82,95,-148,-20,B)+sector(82,95,-12,148,B)+P("M89 38H111L149 152H124L100 74L76 152H51Z",B)+P("M88 122H112L121 150H79Z",R))
o["2-clock-hands"] = ("Clock hands", "Two hands and the sweep of a third",
    P("M91 18H109L114 34L48 178H22Z",B)+P("M119 46L178 178H151L106 76Z",B)+sector(48,62,137,223,R).replace("<path",'<path transform="translate(0 -14)"'))
o["3-portal"] = ("Portal", "An arched gateway with something behind it",
    P("M96 16C58 52 34 104 28 178H54C58 122 72 84 96 56Z",B)+P("M104 16C142 52 166 104 172 178H146C142 122 128 84 104 56Z",B)+P("M100 82C86 102 78 128 75 152H125C122 128 114 102 100 82Z",R))
o["4-cut-disc"] = ("Cut disc", "A ring plate with the A cut out of it",
    f'<defs><mask id="m"><rect width="200" height="200" fill="#fff"/><path fill="#000" d="M86 0H114L186 200H150L133 150H67L50 200H14ZM100 52L78 116H122Z"/></mask></defs><g mask="url(#m)"><circle cx="100" cy="100" r="92" fill="{B}"/></g>'+P("M100 60L81 113H119Z",R))
o["5-ascent"] = ("Ascent", "Two plates stacked into a peak",
    P("M100 18L178 174H148L100 78L52 174H22Z",B)+P("M100 92L141 174H115L100 144L85 174H59Z",R))
bands = [(20,58,0),(58,80,-13),(80,112,0),(112,128,15),(128,150,-5),(150,180,0)]
o["6-surge"] = ("Surge", "The desktop glitch, frozen mid-tear",
    "".join(f'<clipPath id="c{i}"><rect x="-40" y="{a}" width="280" height="{b-a-2.5}"/></clipPath><g transform="translate({x} 0)"><g clip-path="url(#c{i})"><path fill-rule="evenodd" fill="{R if i in (1,3) else B}" d="{SOLID}"/></g></g>' for i,(a,b,x) in enumerate(bands)))
o["7-crystal"] = ("Crystal", "A mage's stone held between two blades",
    P("M92 16L98 40L56 178H22Z",B)+P("M108 16L102 40L144 178H178Z",B)+P("M100 74L121 112L100 164L79 112Z",R)+P("M100 74L121 112L100 164Z",D))
o["8-orbit"] = ("Orbit", "One bold A crossed by a turning ring",
    f'<defs><mask id="n"><rect width="200" height="200" fill="#fff"/><g transform="rotate(-20 100 116)"><path d="M6 116A94 27 0 0 0 194 116" fill="none" stroke="#000" stroke-width="25"/></g></mask></defs><g mask="url(#n)"><path fill="{B}" d="M84 22H116L172 178H138L100 68L62 178H28Z"/></g><g transform="rotate(-20 100 116)"><path d="M6 116A94 27 0 0 0 194 116" fill="none" stroke="{R}" stroke-width="13"/></g>')
W, H = 620, 470; sheet = Image.new("RGB", (W*3, H*3), "#0b0b0b"); d = ImageDraw.Draw(sheet); font = lambda n, s: ImageFont.truetype(f"../res/font/{n}.ttf", s)
cur = open("0-split.svg").read().split(">",1)[1].rsplit("</svg>",1)[0]
for i, (k, (name, why, body)) in enumerate([("0-current", ("First logo", "Split segments, red bar", cur))] + list(o.items())):
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200">{body}</svg>'
    if k[0] != "0": open(k+".svg","w").write(svg)
    x, y = i%3*W, i//3*H; d.rectangle((x+6,y+6,x+W-6,y+H-6), fill="#141313")
    for size, cx, cy, hub in ((270,x+190,y+180,0),(140,x+475,y+180,92)):
        png = subprocess.run(["rsvg-convert","-w",str(size)], input=svg.encode(), capture_output=True, check=True).stdout
        import io; im = Image.open(io.BytesIO(png)).convert("RGBA")
        if hub: d.ellipse((cx-hub-14,cy-hub-14,cx+hub+14,cy+hub+14), fill="#050505"); d.ellipse((cx-hub+6,cy-hub+6,cx+hub-6,cy+hub-6), fill="#171616"); d.arc((cx-hub-5,cy-hub-5,cx+hub+5,cy+hub+5), 268, 306, fill=R, width=7)
        sheet.paste(im, (cx-size//2, cy-size//2), im)
    d.text((x+36,y+362), name if k[0]=="0" else f"{k[0]}  {name}", font=font("bold",32), fill="#eceae2"); d.text((x+36,y+406), why, font=font("medium",22), fill="#aea8a9")
sheet.save("overview.png")
