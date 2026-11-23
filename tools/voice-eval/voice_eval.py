#!/usr/bin/env python3
"""P14 F3: accuracy harness for the voice model. Mac only, not shipped, not part of the build.

Reads a folder of WAV files (16 kHz mono 16-bit) and a CSV of what was said, runs the SAME model files the app downloads through
sherpa-onnx, and prints word error rate, amount accuracy and real-time factor per language.

    pip install sherpa-onnx numpy
    python3 -I tools/voice-eval/voice_eval.py --audio ~/recordings --csv tools/voice-eval/expected.csv \
        --model-dir "../voice-model-v1" --engine whisper-tiny-int8

The audio stays OUTSIDE the repo (the path is an argument). Only the CSV of expected text may be committed.
CSV columns: file,language,text,amounts (amounts in rupees, ";" between several, empty for none; language en|hinglish|hi). expected.csv holds the 100 J2 messages: record m001.wav .. m100.wav.
Model dir holds the manifest's files: tiny-encoder.int8.onnx, tiny-decoder.int8.onnx, tiny-tokens.txt (names as in the manifest).
Tests of the scoring itself: python3 -I tools/voice-eval/voice_eval.py --selftest
"""
import argparse, csv, re, sys, time, unicodedata, wave
from collections import defaultdict
from pathlib import Path

DEVANAGARI_DIGITS = {ord(c): str(i) for i, c in enumerate("०१२३४५६७८९")}
WHISPER_LANG = {"en": "en", "hinglish": "hi", "hi": "hi"}  # roman Hinglish is asked as Hindi: the app does the same until a setting says otherwise


def normalise(text: str) -> list[str]:
    """Lower case, no punctuation, Devanagari digits as 0-9. Letters and combining marks are kept (Hindi needs them)."""
    t = unicodedata.normalize("NFC", text).lower().translate(DEVANAGARI_DIGITS)
    t = "".join(ch if (ch.isalnum() or unicodedata.category(ch).startswith("M") or ch.isspace()) else " " for ch in t)
    return t.split()


def word_errors(ref: list[str], hyp: list[str]) -> int:
    prev = list(range(len(hyp) + 1))
    for i, r in enumerate(ref, 1):
        cur = [i]
        for j, h in enumerate(hyp, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (r != h)))
        prev = cur
    return prev[-1]


def amounts_in(text: str) -> list[int]:
    """Whole-number amounts written as digits (a thousands comma is allowed). Spoken number words are NOT read here: that is the app's
    normaliser's job, so a model that writes 'two fifty' is scored as missing the amount."""
    t = text.translate(DEVANAGARI_DIGITS)
    return [int(m.replace(",", "")) for m in re.findall(r"\d[\d,]*", t) if m.replace(",", "").isdigit()]


def amounts_ok(expected: list[int], got: list[int]) -> bool:
    return sorted(expected) == sorted(got)


def read_wav(path: Path):
    import numpy as np
    with wave.open(str(path), "rb") as w:
        if (w.getframerate(), w.getnchannels(), w.getsampwidth()) != (16000, 1, 2):
            raise ValueError(f"{path.name}: need 16 kHz mono 16-bit, got {w.getframerate()} Hz, {w.getnchannels()} ch, {8 * w.getsampwidth()} bit")
        pcm = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16)
    return pcm.astype(np.float32) / 32768.0, len(pcm) / 16000


def make_recogniser(model_dir: Path, language: str, threads: int):
    import sherpa_onnx
    enc, dec, tok = (next(model_dir.glob(p)) for p in ("*encoder*.onnx", "*decoder*.onnx", "*tokens.txt"))
    return sherpa_onnx.OfflineRecognizer.from_whisper(encoder=str(enc), decoder=str(dec), tokens=str(tok), language=language, task="transcribe", num_threads=threads)


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--audio", type=Path)
    ap.add_argument("--csv", type=Path)
    ap.add_argument("--model-dir", type=Path)
    ap.add_argument("--engine", default="whisper", help="a label for the table (the model you point at)")
    ap.add_argument("--threads", type=int, default=2, help="2 is about what a phone gives it")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args(argv)
    if a.selftest:
        return selftest()
    if not (a.audio and a.csv and a.model_dir):
        ap.error("--audio, --csv and --model-dir are required")

    rows = list(csv.DictReader(a.csv.open(encoding="utf-8")))
    recognisers = {}
    stats = defaultdict(lambda: {"n": 0, "words": 0, "errs": 0, "amt_n": 0, "amt_ok": 0, "audio": 0.0, "decode": 0.0})
    misses = []
    for r in rows:
        lang = r["language"].strip()
        if lang not in WHISPER_LANG:
            print(f"skip {r['file']}: unknown language {lang!r}", file=sys.stderr)
            continue
        path = a.audio / r["file"]
        if not path.exists():
            print(f"skip {r['file']}: no such file in {a.audio}", file=sys.stderr)
            continue
        hint = WHISPER_LANG[lang]
        if hint not in recognisers:
            recognisers[hint] = make_recogniser(a.model_dir, hint, a.threads)
        rec = recognisers[hint]
        samples, seconds = read_wav(path)
        t0 = time.perf_counter()
        s = rec.create_stream()
        s.accept_waveform(16000, samples)
        rec.decode_stream(s)
        took = time.perf_counter() - t0
        hyp = s.result.text.strip()
        ref_words, hyp_words = normalise(r["text"]), normalise(hyp)
        st = stats[lang]
        st["n"] += 1
        st["words"] += len(ref_words)
        st["errs"] += word_errors(ref_words, hyp_words)
        st["audio"] += seconds
        st["decode"] += took
        want = [int(x) for x in r.get("amounts", "").split(";") if x.strip()]
        if want:
            st["amt_n"] += 1
            ok = amounts_ok(want, amounts_in(hyp))
            st["amt_ok"] += ok
            if not ok:
                misses.append(f"  {r['file']}: wanted {want}, heard {hyp!r}")

    print(f"\nengine: {a.engine}   threads: {a.threads}\n")
    print(f"{'language':10} {'clips':>5} {'WER %':>7} {'amount ok':>12} {'RTF':>6}")
    for lang in ("en", "hinglish", "hi"):
        st = stats.get(lang)
        if not st or not st["n"]:
            continue
        wer = 100 * st["errs"] / max(st["words"], 1)
        amt = f"{st['amt_ok']}/{st['amt_n']}" + (f" ({100 * st['amt_ok'] / st['amt_n']:.0f}%)" if st["amt_n"] else "")
        print(f"{lang:10} {st['n']:5d} {wer:7.1f} {amt:>12} {st['decode'] / max(st['audio'], 1e-9):6.2f}")
    if misses:
        print("\namount misses:")
        print("\n".join(misses))
    print("\nRTF = decode time / audio length on THIS Mac; a phone is several times slower (the app's self-test measures the phone).")
    return 0


def selftest() -> int:
    assert normalise("Auto 250, dinner 300!") == ["auto", "250", "dinner", "300"]
    assert normalise("चाय ₹२०") == ["चाय", "20"], normalise("चाय ₹२०")
    assert word_errors(["a", "b", "c"], ["a", "x", "c"]) == 1
    assert word_errors(["a", "b"], []) == 2 and word_errors([], ["a"]) == 1
    assert amounts_in("auto 250 and dinner 1,300") == [250, 1300]
    assert amounts_in("चाय २०") == [20]
    assert amounts_ok([250, 300], [300, 250]) and not amounts_ok([250], [25])
    print("voice_eval selftest ok")
    return 0


if __name__ == "__main__":
    sys.exit(main())
