#!/usr/bin/env python3
"""Cuts the ElevenLabs batch recordings into one clip per line and writes the app's manifest.

Inputs (in WORK, default /tmp/el): batches.json (from the generation step), b<N>.mp3, and per batch
either t/b<N>.txt (word start/end times from ElevenLabs, "s0 e0 s1 e1 ...") or b<N>.json (the `words` array as returned) or an entry in
t/breaks.json (where each <break> starts, for the guide batches).
Output: app/src/main/assets/voice/<lang>/<id>.mp3 and app/src/main/assets/voice/clips.tsv.
Usage: python3 tools/voice/slice.py [WORK]
"""
import hashlib, json, pathlib, subprocess, sys, unicodedata

WORK = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "/tmp/el")
OUT = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/assets/voice"
LEAD, TAIL = 0.05, 0.12   # seconds kept before the first and after the last word

def clip_id(lang, text):
    return hashlib.sha1(f"{lang}\t{text}".encode()).hexdigest()[:12]

def duration(f):
    return float(subprocess.check_output(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(f)]))

def cut(src, start, end, dst, trim_silence):
    dst.parent.mkdir(parents=True, exist_ok=True)
    trim = ("silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.04,areverse,"
            "silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.08,areverse,") if trim_silence else ""
    # Peak to about -1 dBFS (the built-in voice is normalised the same way), short fades so cuts never click.
    probe = subprocess.run(["ffmpeg", "-hide_banner", "-ss", f"{start:.3f}", "-to", f"{end:.3f}", "-i", str(src),
                            "-af", trim + "volumedetect", "-f", "null", "-"], capture_output=True, text=True).stderr
    peak = float(probe.split("max_volume:")[1].split("dB")[0])
    gain = min(-1.0 - peak, 9.0)
    length = end - start
    af = f"{trim}volume={gain:.2f}dB,afade=t=in:d=0.006,areverse,afade=t=in:d=0.02,areverse"
    subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-ss", f"{start:.3f}", "-to", f"{end:.3f}",
                    "-i", str(src), "-af", af, "-ac", "1", "-ar", "44100", "-c:a", "libmp3lame", "-b:a", "64k",
                    "-map_metadata", "-1", str(dst)], check=True)

batches = json.load(open(WORK / "batches.json", encoding="utf-8"))
# Only lines the app still speaks (tools/voice/lines.tsv); a line re-recorded after a copy change lives in a later
# batch, and its old take is skipped here.
LINES = pathlib.Path(__file__).resolve().parent / "lines.tsv"
wanted = {tuple(l.split("\t")[0:3:2]) for l in LINES.read_text(encoding="utf-8").splitlines() if l.strip()}
breaks = json.load(open(WORK / "t/breaks.json"))
rows = []
for n, b in enumerate(batches):
    src, items, lang = WORK / f"b{n}.mp3", b["items"], b["lang"]
    if not src.exists():
        print(f"b{n}.mp3 not recorded yet, skipped", file=sys.stderr)
        continue
    total = duration(src)
    if f"b{n}" in breaks:  # guide lines: one <break> between lines
        marks = breaks[f"b{n}"]
        assert len(marks) == len(items) - 1, (n, len(marks), len(items))
        bounds = [0.0] + marks + [total]
        spans = [(max(0.0, bounds[i] - 0.02), bounds[i + 1] - 0.02) for i in range(len(items))]
        trim = True
    else:  # word lists: ElevenLabs word timings
        tf, jf = WORK / f"t/b{n}.txt", WORK / f"b{n}.json"
        if tf.exists():
            t = [float(x) for x in open(tf).read().split()]
        else:  # the `words` array exactly as ElevenLabs returned it
            words = [w for w in json.load(open(jf, encoding="utf-8")) if w.get("type", "word") == "word" and not w["text"].startswith(("<", "time=", "/>"))]
            t = [x for w in words for x in (float(w["start"]), float(w["end"]))]
        assert len(t) == 2 * len(items), (n, len(t), len(items))
        s, e = t[0::2], t[1::2]
        spans = []
        for i in range(len(items)):
            lo = 0.0 if i == 0 else (e[i - 1] + s[i]) / 2
            hi = total if i == len(items) - 1 else (e[i] + s[i + 1]) / 2
            spans.append((max(lo, s[i] - LEAD), min(hi, e[i] + TAIL)))
        trim = False
    for text, (a, z) in zip(items, spans):
        if text in b.get("skip", ()):  # a take that came out wrong (dropped or unclear); re-recorded later
            continue
        if (lang, text) not in wanted or any(r[1] == text and r[0] == lang for r in rows):
            continue
        cid = clip_id(lang, text)
        cut(src, a, z, OUT / lang / f"{cid}.mp3", trim)
        rows.append((lang, text, f"voice/{lang}/{cid}.mp3"))

keep = {OUT.parent / r[2] for r in rows}
for old in OUT.glob("*/*.mp3"):
    if old not in keep:
        old.unlink()

with open(OUT / "clips.tsv", "w", encoding="utf-8") as f:
    f.write("# lang\ttext\tasset  (made by tools/voice/slice.py; voices: Devi tutor EN, Devi encouraging HI, ElevenLabs)\n")
    for r in rows:
        f.write("\t".join(r) + "\n")
print(len(rows), "clips")
