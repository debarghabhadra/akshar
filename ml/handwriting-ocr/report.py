"""Parent report page: each word the child meant, how it came out, and where the writing differed,
with the letters marked on the child's own handwriting. Gentle wording; never a diagnosis."""
import base64, html
from collections import Counter
import numpy as np
import cv2

CORAL = "#E87A5D"; SAGE = "#7FA37A"; CREAM = "#FAF7F0"; INK = "#2E2A26"; MUTED = "#6B645C"
KIND_TITLE = {
    "reversal": "Letters written backwards or flipped (b/d, p/q)",
    "lookalike": "Letters that look alike, mixed up",
    "order": "Letters in a different order",
    "missing": "Letters left out",
    "extra": "Extra letters",
    "matra": "Matras (vowel signs)",
    "letter": "Other letter changes",
}
KIND_TIP = {
    "reversal": "Very common while children learn to read and write. Tracing the letter with a finger and saying its sound helps.",
    "lookalike": "Practising the pair side by side, slowly, helps tell them apart.",
    "order": "Saying the word slowly, sound by sound, while writing helps keep letters in order.",
    "missing": "Clapping the sounds in the word before writing it helps catch every letter.",
    "extra": "Saying each sound once while writing it helps.",
    "matra": "Listening for short and long vowel sounds (ि / ी, ु / ू) helps choose the matra.",
    "letter": "Writing the word again together, slowly, helps.",
}


def _img_tag(img, boxes, marked, max_h=90):
    im = cv2.cvtColor(img, cv2.COLOR_GRAY2BGR) if img.ndim == 2 else img.copy()
    for k, b in enumerate(boxes):
        if b is None:
            continue
        col = (0x5D, 0x7A, 0xE8) if k in marked else (0x7A, 0xA3, 0x7F)
        cv2.rectangle(im, (b[0], b[1]), (b[2] - 1, b[3] - 1), col, 2 if k in marked else 1)
    s = min(1.0, max_h / im.shape[0]) if im.shape[0] > max_h else max_h / im.shape[0]
    im = cv2.resize(im, (int(im.shape[1] * s), int(im.shape[0] * s)))
    ok, png = cv2.imencode(".png", im)
    return f'<img alt="the word as written" src="data:image/png;base64,{base64.b64encode(png.tobytes()).decode()}">'


def _meant(r):
    """On free writing the meant word is the guesser's, so it is shown as a guess with its options."""
    if not r.get("guessed"):
        return f'<span class="lab">Meant</span> <b>{html.escape(r["meant"])}</b>'
    alts = [a for a in r.get("alts", []) if a != r["meant"]][:2]
    more = f' <span class="lab">or {html.escape(" / ".join(alts))}</span>' if alts else ""
    return f'<span class="lab">Maybe meant</span> <b>{html.escape(r["meant"])}</b>{more}'


def render(page, results, script, title="Show Ollie my writing: what we noticed"):
    """page: the photo (BGR or grey) or None. results: [{meant, reading, findings, image?}]"""
    sure = [r for r in results if r.get("sure", True)]
    check = [r for r in results if not r.get("sure", True)]
    counts = Counter(f["kind"] for r in sure for f in r["findings"])
    right = [r["meant"] for r in sure if not r["findings"]]
    rows, maybe = [], []
    for r in results:
        rd = r["reading"]
        if r in check and rd is not None:
            img = r.get("image")
            if img is None and page is not None and rd.get("box"):
                x0, y0, x1, y1 = rd["box"]; img = page[y0:y1, x0:x1]
            marked = {k for f in r["findings"] for k in f["letters"]}
            pic = _img_tag(img, [l.get("box") for l in rd["letters"]], marked) if img is not None else ""
            notes = "".join(f"<li>{html.escape(f['note'])}?</li>" for f in r["findings"]) or "<li>Probably written as meant.</li>"
            maybe.append(f"""<div class="word"><div class="pic">{pic}</div><div class="txt">
              <div class="pair">{_meant(r)}
              <span class="lab">Ollie's best guess</span> <b>{html.escape(rd['literal'])}</b></div>
              <ul class="tip">{notes}</ul></div></div>""")
            continue
        if r["findings"] and rd is not None:
            marked = {k for f in r["findings"] for k in f["letters"]}
            img = r.get("image")
            if img is None and page is not None and rd.get("box"):
                x0, y0, x1, y1 = rd["box"]
                img = page[y0:y1, x0:x1]
            boxes = [l.get("box") for l in rd["letters"]]
            pic = _img_tag(img, boxes, marked) if img is not None else ""
            notes = "".join(f"<li>{html.escape(f['note'])}</li>" for f in r["findings"])
            rows.append(f"""<div class="word"><div class="pic">{pic}</div><div class="txt">
              <div class="pair">{_meant(r)}
              <span class="lab">Came out as</span> <b class="came">{html.escape(rd['literal'])}</b></div>
              <ul>{notes}</ul></div></div>""")
    summary = "".join(f"<li><b>{KIND_TITLE.get(k, k)}</b>: {n}. <span class='tip'>{KIND_TIP.get(k, '')}</span></li>" for k, n in counts.most_common())
    return f"""<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>{html.escape(title)}</title><style>
body{{background:{CREAM};color:{INK};font:16px/1.5 system-ui,-apple-system,"Noto Sans Devanagari",sans-serif;margin:0;padding:24px;max-width:860px}}
h1{{font-size:24px;margin:0 0 4px}} .note{{color:{MUTED};font-size:14px}}
.card{{background:#fff;border-radius:16px;padding:16px 20px;margin:16px 0;box-shadow:0 1px 3px rgba(0,0,0,.06)}}
.word{{display:flex;gap:16px;align-items:center;padding:12px 0;border-top:1px solid #eee}} .word:first-child{{border-top:0}}
.pic img{{border-radius:8px;max-width:340px}} .lab{{color:{MUTED};font-size:13px;margin-right:4px}} .came{{color:{CORAL}}}
ul{{margin:6px 0 0 18px;padding:0}} .tip{{color:{MUTED}}} .right{{color:{SAGE}}}
.key span{{display:inline-block;width:12px;height:12px;border-radius:3px;margin:0 4px -1px 10px}}
</style></head><body>
<h1>{html.escape(title)}</h1>
<p class="note">For grown-ups. This shows patterns in one page of writing to help choose what to practise. <b>This is not a diagnosis.</b> Ollie reads handwriting letter by letter and can misread messy letters, so please check each one.</p>
<div class="card"><b>What came up most</b><ul>{summary or ('<li>Ollie couldn\'t read this page clearly enough to be sure. Please check the words below.</li>' if maybe else '<li>Everything was written just as meant.</li>')}</ul></div>
{f'<div class="card right"><b>Written just right:</b> {html.escape(", ".join(right))}</div>' if right else ''}
{f'<div class="card"><b>Please check these words</b> <span class="note">Ollie wasn\'t sure how to read them. Look at the writing and fix anything Ollie got wrong.</span>{"".join(maybe)}</div>' if maybe else ''}
<div class="card"><b>Word by word</b> <span class="key"><span style="background:{CORAL}"></span>where it differed<span style="background:{SAGE}"></span>as meant</span>{''.join(rows) or '<p>Nothing to show.</p>'}</div>
</body></html>"""
