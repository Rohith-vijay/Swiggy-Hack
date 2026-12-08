"""Builds the prototype video composition and its script from one scene list.

Usage: python video/build.py <output-folder>     (the folder must already hold captures/)
Writes <output-folder>/composition/index.html and video/SCRIPT.md. Needs ffmpeg on PATH.
Edit SCENES below to change wording or timing, then rebuild and re-render.
"""
import html
import json
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
OUT = Path(sys.argv[1] if len(sys.argv) > 1 else "brag-output").resolve()
CAP = OUT / "captures"
COMP = OUT / "composition"
ASSETS = COMP / "assets"

# Crops are in screenshot pixels (screens were taken at 2x): (x, y, width, height).
CHAT = (0, 188, 1022, 882)
CROPS = {
    "01": ("01-chat-window-opens", CHAT),
    "02": ("02-chat-first-join", CHAT),
    "03": ("03-chat-second-join", CHAT),
    "04": ("04-chat-pizza-waits", CHAT),
    "05": ("05-chat-unlocked", CHAT),
    "06": ("06-chat-third-refused", CHAT),
    "fee-alone": ("02-fee-alone", None),
    "fee-two": ("03-fee-two", None),
    "fee-wait": ("04-fee-pizza-waits", None),
    "fee-four": ("05-fee-unlocked", None),
    "fee-nine": ("08-fee-nine", None),
    "runs": ("09-rider-plan", (0, 0, 1432, 460)),
    "pay": ("11-split-pay-confirmed", (0, 0, 1432, 925)),
    "collect": ("12-collect-late", None),
    "small": ("14-too-small", None),
    "mcp": ("20-mcp", None),
    "batch": ("22-batch", (424, 262, 2340, 1448)),
    "money": ("09-rider-plan", (0, 505, 1432, 640)),
}

LADDER = ["₹65", "₹33", "₹25", "₹15"]

# kind, seconds, section, headline, sub-line, then what is shown.
SCENES = [
    dict(kind="hook", dur=5, section="", head="Mess dinner is bad again.",
         sub="So five students order food. Separately."),
    dict(kind="problem", dur=8, section="THE PROBLEM", head="Five orders. Five fees. Five trips.",
         sub="All to the same hostel gate, at the same dinner hour."),
    dict(kind="title", dur=7, section="", head="Huddle Windows",
         sub="One shared 15-minute delivery to the hostel gate. The more who join, the less each pays.",
         note="A student team prototype for Swiggy Food for Thought 2.0, not a Swiggy product. "
              "Made for campuses that allow delivery up to the gate."),
    dict(kind="chat", dur=9, section="1 · IT STARTS IN THE GROUP CHAT", head="A bad mess night opens a window",
         sub="Two complaints, and the bot offers a 9:00–9:15 PM delivery to Gate 2.", img="01",
         points=["No app to learn", "Just chat", "Orders close at 8:20 PM"]),
    dict(kind="chat", dur=9, section="2 · HONEST PRICING", head="Alone, you gain nothing. We say so.",
         sub="One student in the window pays ₹65 delivery.", img="02", fee="fee-alone", step=0),
    dict(kind="chat", dur=7, section="3 · FRIENDS JOIN", head="A second student halves the fee",
         sub="Orders are typed like normal messages. Notes such as “no raita” are kept.", img="03",
         fee="fee-two", step=1),
    dict(kind="chat", dur=9, section="4 · A SECOND RESTAURANT", head="It needs two people to unlock",
         sub="Until then the pizza order waits, and nobody else’s fee changes.", img="04", fee="fee-wait", step=1),
    dict(kind="chat", dur=8, section="4 · A SECOND RESTAURANT", head="“Same pizza for me” unlocks it",
         sub="Two restaurants, one delivery. All four pay ₹25.", img="05", fee="fee-four", step=2),
    dict(kind="chat", dur=7, section="GUARDRAIL", head="At most two restaurants per window",
         sub="A third is politely refused, so the route stays short and the food stays warm.", img="06",
         points=["Short route", "Warm food", "Start another window any time"]),
    dict(kind="chat", dur=9, section="5 · THE HOSTEL JOINS IN", head="Nine join: delivery falls as low as ₹15",
         sub="₹15 on the biryani side, ₹21 on the pizza side. 4 of the 9 are simulated neighbours.", img="05",
         fee="fee-nine", step=3, note="Mobina saves ₹30 against ordering alone. The solo price is illustrative."),
    dict(kind="image", dur=10, section="6 · CUTOFF", head="9 deliveries become 2 rider runs",
         sub="Google OR-Tools plans pickups and tells kitchens when to start. A rider carries up to 10 items.",
         img="runs", note="Rider dispatch is simulated: it needs Swiggy’s support."),
    dict(kind="image", dur=9, section="7 · SPLIT PAY", head="Everyone pays their own share by UPI",
         sub="Food, delivery and platform fee. The host confirms each payment.", img="pay",
         note="Dry run: no order is placed and the demo QR codes cannot move money."),
    dict(kind="image", dur=9, section="8 · AT THE GATE", head="One student collects for everyone",
         sub="Arrives late? Each member gets a ₹25 credit, a promise we propose.", img="collect"),
    dict(kind="image", dur=6, section="IF TOO FEW JOIN", head="Normal delivery. Nobody is stuck.",
         sub="A window needs at least 3 students to pool.", img="small"),
    dict(kind="image", dur=13, section="SWIGGY MCP", head="Real Swiggy data where it exists",
         sub="Connected: addresses, restaurants, menus and cart prices from Swiggy Food MCP. Ordering is blocked.",
         img="mcp",
         note="This recording uses sample data. The live path is built and tested on a mock, not yet on a real account."),
    dict(kind="image", dur=8, section="IT IS FEASIBLE", head="The routing engine already works",
         sub="Orders share a run only when the detour is small, and the map shows why.", img="batch",
         note="From Gate Windows, our earlier build, which this idea reuses."),
    dict(kind="stats", dur=12, section="WHY IT MATTERS", head="One 9-student window",
         sub="Less delivery spend for students, fewer trips for Swiggy.",
         stats=[("₹258", "saved by students on delivery"), ("9 → 2", "deliveries become rider runs"),
                ("₹291", "lower delivery cost"), ("₹33", "left after paying riders, before ₹15 runner reward")],
         img="money",
         note="Demo window. Delivery costs and fees are our assumptions, not Swiggy figures."),
    dict(kind="cards", dur=11, section="WHAT WE STILL HAVE TO PROVE", head="The honest risks",
         sub="A pilot has to answer these.",
         cards=[("Late runs lose money", "In the 15-minute-late demo the delivery margin falls to −⁠₹107."),
                ("Riders as a group earn less", "2 pooled runs pay ₹114. 9 solo trips would pay about ₹351."),
                ("Will students wait?", "Not yet measured. It decides everything else.")]),
    dict(kind="cards", dur=11, section="THE PILOT", head="One hostel, one gate",
         sub="Proposed next step.",
         cards=[("From Swiggy", "Pooled carts, batched dispatch and split payment."),
                ("We measure", "Joins per window, on-time rate, delivery cost per order, repeat use."),
                ("We scale when", "Windows fill, arrive on time and cover their delivery cost.")]),
    dict(kind="close", dur=6, section="", head="Order together. Pay less. One gate.",
         sub="Huddle Windows · KL University CSE team · Swiggy Food for Thought 2.0"),
]


def prepare_assets():
    ASSETS.mkdir(parents=True, exist_ok=True)
    sizes = {}
    for name, (source, crop) in CROPS.items():
        target = ASSETS / f"{name}.png"
        command = ["ffmpeg", "-v", "error", "-y", "-i", str(CAP / f"{source}.png")]
        if crop:
            x, y, w, h = crop
            command += ["-vf", f"crop={w}:{h}:{x}:{y}"]
        subprocess.run(command + ["-frames:v", "1", str(target)], check=True)
        header = target.read_bytes()[16:24]
        sizes[name] = (int.from_bytes(header[:4], "big"), int.from_bytes(header[4:], "big"))
    return sizes


def fit(size, box_w, box_h):
    scale = min(box_w / size[0], box_h / size[1])
    return round(size[0] * scale), round(size[1] * scale)


def esc(text):
    return html.escape(text, quote=False)


def picture(name, sizes, box_w, box_h, css="shot"):
    w, h = fit(sizes[name], box_w, box_h)
    return f'<img class="{css}" src="assets/{name}.png" width="{w}" height="{h}" alt="">'


def body(scene, sizes):
    kind = scene["kind"]
    head, sub = esc(scene["head"]), esc(scene["sub"])
    note = f'<div class="note in">{esc(scene["note"])}</div>' if scene.get("note") else ""
    header = (f'<div class="header"><div class="chip in">{esc(scene["section"])}</div>'
              f'<div class="head in">{head}</div><div class="sub in">{sub}</div></div>')
    if kind == "hook":
        return f'<div class="center"><div class="giant in">{head}</div><div class="lead in orange">{sub}</div></div>'
    if kind == "problem":
        people = [("Rohith", "Biryani"), ("Mobina", "Biryani"), ("Sneha", "Pizza"),
                  ("Meghana", "Pizza"), ("Pooja", "Chicken 65")]
        cards = "".join(
            f'<div class="person in"><div class="who">{n}</div><div class="dish">{d}</div>'
            f'<div class="fee">1 delivery fee</div><div class="fee">1 rider trip</div></div>' for n, d in people)
        return header + f'<div class="people">{cards}</div><div class="gate in">One hostel gate</div>'
    if kind == "title":
        return (f'<div class="center"><div class="logo in">HW</div><div class="giant in">{head}</div>'
                f'<div class="lead in">{sub}</div></div>{note}')
    if kind == "close":
        return (f'<div class="center"><div class="logo in">HW</div><div class="giant in">{head}</div>'
                f'<div class="lead in muted">{sub}</div></div>')
    if kind == "chat":
        chat = picture(scene["img"], sizes, 880, 700)
        right = ""
        if scene.get("fee"):
            right += picture(scene["fee"], sizes, 840, 400, "shot in")
        if "step" in scene:
            steps = []
            for i, value in enumerate(LADDER):
                state = "now" if i == scene["step"] else ("past" if i < scene["step"] else "later")
                steps.append(f'<div class="rung {state}">{value}</div>')
            right += ('<div class="ladder-title in">Delivery fee per student</div>'
                      f'<div class="ladder in">{"<span>→</span>".join(steps)}</div>')
        for point in scene.get("points", []):
            right += f'<div class="point in">{esc(point)}</div>'
        return header + f'<div class="split"><div class="left in">{chat}</div><div class="right">{right}</div></div>{note}'
    if kind == "image":
        return header + f'<div class="stage in">{picture(scene["img"], sizes, 1680, 660)}</div>{note}'
    if kind == "stats":
        stats = "".join(f'<div class="stat in"><b>{esc(v)}</b><span>{esc(label)}</span></div>'
                        for v, label in scene["stats"])
        return (header + f'<div class="split"><div class="stats">{stats}</div>'
                f'<div class="right in">{picture(scene["img"], sizes, 760, 640)}</div></div>{note}')
    if kind == "cards":
        cards = "".join(f'<div class="card in"><b>{esc(t)}</b><span>{esc(d)}</span></div>'
                        for t, d in scene["cards"])
        return header + f'<div class="cards">{cards}</div>'
    raise ValueError(kind)


PAGE = """<!doctype html>
<html lang="en" data-resolution="landscape">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=1920, height=1080">
<title>Huddle Windows prototype walkthrough</title>
<script src="https://cdn.jsdelivr.net/npm/gsap@3.15.0/dist/gsap.min.js"></script>
<style>
  * { margin: 0; padding: 0; box-sizing: border-box; }
  html, body { width: 1920px; height: 1080px; overflow: hidden; background: #0b1120; color: #f8fafc;
    font-family: system-ui, "Segoe UI", sans-serif; }
  #root { position: relative; width: 100%; height: 100%; overflow: hidden; }
  .bg { position: absolute; inset: 0; background: radial-gradient(1200px 700px at 85% -10%, #3a2412 0%, #0b1120 65%); }
  .scene { position: absolute; inset: 0; }
  .inner { position: absolute; inset: 0; }
  .header { position: absolute; left: 100px; right: 100px; top: 56px; }
  .chip { display: inline-block; font-size: 28px; font-weight: 800; letter-spacing: 1px; color: #0b1120;
    background: #fc8019; border-radius: 999px; padding: 8px 22px; }
  .head { font-size: 60px; font-weight: 800; line-height: 1.15; margin-top: 16px; }
  .sub { font-size: 31px; color: #cbd5e1; margin-top: 8px; line-height: 1.35; }
  .center .giant { white-space: nowrap; }
  .center { position: absolute; inset: 0; display: flex; flex-direction: column; align-items: center;
    justify-content: center; text-align: center; padding: 0 60px; }
  .giant { font-size: 96px; font-weight: 800; line-height: 1.1; }
  .lead { font-size: 44px; color: #e2e8f0; margin-top: 34px; line-height: 1.35; max-width: 1400px; }
  .orange { color: #fc8019; } .muted { color: #cbd5e1; }
  .logo { width: 128px; height: 128px; border-radius: 32px; background: #fc8019; color: #0b1120; font-size: 56px;
    font-weight: 900; display: flex; align-items: center; justify-content: center; margin-bottom: 36px; }
  .note { position: absolute; left: 100px; right: 100px; bottom: 30px; font-size: 28px; color: #cbd5e1;
    text-align: center; }
  .shot { display: block; border-radius: 22px; box-shadow: 0 30px 70px rgba(0,0,0,.5); background: #fff; }
  .split { position: absolute; left: 100px; right: 100px; top: 290px; height: 710px; display: flex; gap: 60px;
    align-items: center; }
  .left { width: 880px; display: flex; justify-content: center; }
  .right { flex: 1; display: flex; flex-direction: column; align-items: center; gap: 26px; }
  .stage { position: absolute; left: 100px; right: 100px; top: 306px; height: 670px; display: flex;
    justify-content: center; align-items: center; }
  .ladder-title { font-size: 28px; color: #cbd5e1; margin-top: 10px; }
  .ladder { display: flex; align-items: center; gap: 18px; font-size: 28px; color: #94a3b8; }
  .rung { font-size: 40px; font-weight: 800; padding: 12px 24px; border-radius: 18px; border: 3px solid #475569;
    color: #94a3b8; }
  .rung.past { color: #f8fafc; border-color: #64748b; }
  .rung.now { color: #0b1120; background: #fc8019; border-color: #fc8019; font-size: 58px; }
  .point { width: 100%; font-size: 40px; font-weight: 700; padding: 30px 40px; border-radius: 22px;
    background: #17223a; border-left: 10px solid #fc8019; }
  .people { position: absolute; left: 100px; right: 100px; top: 360px; display: flex; gap: 30px; }
  .person { flex: 1; background: #17223a; border-radius: 26px; padding: 36px 20px; text-align: center; }
  .who { font-size: 40px; font-weight: 800; } .dish { font-size: 30px; color: #fc8019; margin: 10px 0 30px; }
  .fee { font-size: 28px; color: #cbd5e1; border-top: 2px solid #334155; padding-top: 18px; margin-top: 18px; }
  .gate { position: absolute; left: 100px; right: 100px; top: 800px; text-align: center; font-size: 44px;
    font-weight: 800; border: 4px dashed #fc8019; border-radius: 26px; padding: 30px; }
  .stats { width: 880px; display: grid; grid-template-columns: 1fr 1fr; gap: 28px; }
  .stat { background: #17223a; border-radius: 26px; padding: 36px 34px; min-height: 250px; }
  .stat b { display: block; font-size: 88px; font-weight: 900; color: #fc8019; }
  .stat span { display: block; font-size: 28px; color: #e2e8f0; line-height: 1.35; margin-top: 8px; }
  .cards { position: absolute; left: 100px; right: 100px; top: 360px; display: flex; gap: 36px; }
  .card { flex: 1; background: #17223a; border-radius: 28px; padding: 48px 40px; min-height: 420px;
    border-top: 10px solid #fc8019; }
  .card b { display: block; font-size: 44px; font-weight: 800; line-height: 1.2; }
  .card span { display: block; font-size: 33px; color: #cbd5e1; line-height: 1.45; margin-top: 28px; }
  .progress { position: absolute; left: 0; bottom: 0; height: 8px; width: 1920px; background: #fc8019;
    transform-origin: 0 50%; }
</style>
</head>
<body>
<div id="root" data-composition-id="main" data-start="0" data-width="1920" data-height="1080" data-duration="__TOTAL__">
<div class="bg"></div>
__SCENES__
<div class="progress" id="progress"></div>
</div>
<script>
  const scenes = __TIMING__;
  const tl = gsap.timeline({ paused: true });
  scenes.forEach(([start, dur], i) => {
    const scene = document.getElementById("s" + i);
    const inner = scene.querySelector(".inner");
    const items = scene.querySelectorAll(".in");
    const step = Math.min(0.14, 1.1 / Math.max(items.length, 1));
    // The first scene is already on screen at 0 s, so the thumbnail is not blank.
    if (i > 0) tl.fromTo(items, { opacity: 0, y: 28 }, { opacity: 1, y: 0, duration: 0.45, ease: "power2.out", stagger: step }, start + 0.05);
    if (i < scenes.length - 1) tl.to(inner, { opacity: 0, duration: 0.3, ease: "power1.in" }, start + dur - 0.3);
  });
  tl.fromTo("#progress", { scaleX: 0 }, { scaleX: 1, duration: __TOTAL__, ease: "none" }, 0);
  window.__timelines["main"] = tl;
</script>
</body>
</html>
"""


def clock(seconds):
    return f"{seconds // 60}:{seconds % 60:02d}"


def shown(scene):
    return {
        "hook": "Large text",
        "problem": "Five student order cards and one gate",
        "title": "Name and one-line idea",
        "chat": "Group chat screen" + (", fee panel and fee ladder" if "step" in scene else " and key points"),
        "image": {"runs": "Rider plan screen", "pay": "Split pay screen", "collect": "Gate collection screen",
                  "small": "Fallback screen", "mcp": "Swiggy MCP capability screen",
                  "batch": "Route map screen"}.get(scene.get("img"), "App screen"),
        "stats": "Four numbers and the money panel",
        "cards": "Three cards",
        "close": "Closing line",
    }[scene["kind"]]


def write_script(total):
    lines = [
        "# Prototype video script",
        "",
        f"Length {clock(total)}, 1920×1080, no voice and no music: the story is carried by the text on screen.",
        "Generated by `video/build.py`. Change the wording there, not here.",
        "",
        "| Time | On screen | Headline | Supporting text |",
        "|---|---|---|---|",
    ]
    start = 0
    for scene in SCENES:
        text = scene["sub"]
        for value, label in scene.get("stats", []):
            text += f" **{value}** {label}."
        for title, detail in scene.get("cards", []):
            text += f" **{title}:** {detail}"
        if scene.get("points"):
            text += " " + " · ".join(scene["points"])
        if scene.get("note"):
            text += f" _{scene['note']}_"
        lines.append(f"| {clock(start)}–{clock(start + scene['dur'])} | {shown(scene)} | {scene['head']} | {text} |")
        start += scene["dur"]
    lines += [
        "",
        "## Where each judging point is shown",
        "",
        "The official site lists these for the prototype video.",
        "",
        "| Judging point | Scenes |",
        "|---|---|",
        "| Problem-solution fit | The problem, the idea, honest pricing |",
        "| Core user journey, start to finish | Steps 1 to 8: chat, join, cutoff, pay, collect |",
        "| Use of Swiggy MCP | The Swiggy MCP scene |",
        "| Feasibility | Rider plan, route map, risks and pilot |",
        "",
        "## Re-making the video",
        "",
        "Start the three services, then run from the project folder:",
        "",
        "```powershell",
        "node video/capture.mjs brag-output/captures",
        "```",
        "",
        "```powershell",
        "python video/build.py brag-output",
        "```",
        "",
        "```powershell",
        "npx hyperframes render brag-output/composition --quality high --output brag-output/brag.mp4",
        "```",
        "",
        "Capturing resets the Huddle demo data. Do not post the video publicly: the competition rules require",
        "Swiggy's approval first. Submit it as a link that only people with the link can open.",
        "",
    ]
    (HERE / "SCRIPT.md").write_text("\n".join(lines), encoding="utf-8", newline="\n")


def main():
    sizes = prepare_assets()
    start, blocks, timing = 0, [], []
    for i, scene in enumerate(SCENES):
        blocks.append(f'<div id="s{i}" class="scene clip" data-start="{start}" data-duration="{scene["dur"]}" '
                      f'data-track-index="1"><div class="inner">{body(scene, sizes)}</div></div>')
        timing.append([start, scene["dur"]])
        start += scene["dur"]
    page = (PAGE.replace("__SCENES__", "\n".join(blocks)).replace("__TIMING__", json.dumps(timing))
            .replace("__TOTAL__", str(start)))
    (COMP / "index.html").write_text(page, encoding="utf-8", newline="\n")
    write_script(start)
    print(f"{len(SCENES)} scenes, {clock(start)}")


main()
