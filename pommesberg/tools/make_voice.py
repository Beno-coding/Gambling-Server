#!/usr/bin/env python3
"""KI-Sprecher für die Trailer (Piper TTS, Stimme "Thorsten", CC0).

    pip install piper-tts numpy
    # Stimmen von https://huggingface.co/rhasspy/piper-voices (de_DE thorsten high + thorsten_emotional medium)
    python3 tools/make_voice.py --voices /pfad/zu/voices --piper /pfad/zu/piper

Schreibt sounds/vo/<version>_<nr>.ogg und sounds/vo/cues.json (Einsatzzeiten für scripts/trailer.gd).
Den Text dafür gibt es lesbar in docs/SPRECHERTEXT.md. Wer eine bessere Stimme hat (eigene Aufnahme,
ElevenLabs …): einfach die .ogg-Dateien mit gleichem Namen ersetzen.
"""
import argparse
import json
import os
import subprocess
import tempfile
import wave

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "sounds", "vo")

# Stil: "n" = Thorsten neutral (high), sonst Emotion aus thorsten_emotional
# (amused, angry, surprised, whisper, neutral …). speed < 1 = schneller.
LINES = {
    "trailer": [
        (0.4, "whisper", 1.0, "Gestern Nacht."),
        (1.7, "whisper", 1.0, "Die Fritteuse … hat übertrieben."),
        (4.6, "n", 0.95, "Eine Million Pommes."),
        (6.4, "n", 0.95, "Mitten im Laden."),
        (10.2, "n", 0.9, "Du hast einen Sauger."),
        (11.6, "amused", 0.95, "Und keine Ausreden."),
        (13.2, "n", 0.9, "Packen."),
        (15.2, "amused", 0.9, "Verkaufen!"),
        (17.1, "n", 0.88, "Upgrades. Roboter. Mehr Saugkraft."),
        (20.4, "n", 0.95, "Jeden Tag ein bisschen weniger Berg."),
        (24.1, "whisper", 1.0, "Bis zweiundzwanzig Uhr."),
        (26.7, "angry", 0.95, "Dann kommt Redo."),
        (30.2, "n", 0.85, "Bratpfanne."),
        (32.1, "n", 0.85, "Ketchup."),
        (34.1, "surprised", 0.85, "Pommes Em Ge!"),
        (36.7, "amused", 1.0, "Feierabend, Redo."),
        (40.3, "surprised", 0.92, "Berg geschafft!"),
        (42.1, "n", 0.92, "Der nächste ist doppelt so groß."),
        (44.5, "n", 1.0, "Pommesberg."),
        (46.4, "n", 0.95, "Bald auf Steam. Jetzt auf die Wunschliste!"),
    ],
    "tiktok": [
        (0.15, "n", 0.88, "Das hier sind eine Million Pommes."),
        (2.15, "amused", 0.9, "Und ich muss alle wegsaugen."),
        (4.2, "n", 0.85, "Packen. Verkaufen."),
        (6.2, "n", 0.85, "Upgrade. Upgrade. Upgrade."),
        (9.0, "whisper", 0.88, "Aber um zweiundzwanzig Uhr …"),
        (11.15, "angry", 0.9, "kommt Redo."),
        (13.1, "n", 0.85, "Bratpfanne."),
        (14.6, "surprised", 0.85, "Pommes Em Ge!"),
        (17.05, "n", 0.9, "Und der nächste Berg ist doppelt so groß."),
        (19.3, "n", 0.95, "Pommesberg. Bald auf Steam."),
    ],
}
LENGTH = {"trailer": 50.0, "tiktok": 22.0}


def lowpass(x, fc, sr):
    n = 1 << int(np.ceil(np.log2(len(x) * 2)))
    X = np.fft.rfft(x, n)
    f = np.fft.rfftfreq(n, 1 / sr)
    X *= 1 / np.sqrt(1 + (f / fc) ** 4)
    return np.fft.irfft(X, n)[: len(x)]


def process(x, sr):
    """Trailer-Stimme: Tiefen anheben, Rauschen/Zischen dämpfen, komprimieren, kleiner Raum."""
    x = x / (np.max(np.abs(x)) + 1e-9)
    low = lowpass(x, 220, sr)
    x = x + low * 0.8                        # mehr Körper
    x = x - (x - lowpass(x, 7500, sr)) * 0.4  # S-Laute etwas weicher
    # einfacher Kompressor (Hüllkurve)
    env = np.abs(x)
    k = int(sr * 0.01)
    env = np.convolve(env, np.ones(k) / k, mode="same")
    thr = 0.18
    gain = np.where(env > thr, (thr + (env - thr) * 0.3) / (env + 1e-9), 1.0)
    x = x * gain
    # kurzer Raum
    n = int(0.35 * sr)
    t = np.arange(n) / sr
    rng = np.random.default_rng(7)
    ir = rng.standard_normal(n) * np.exp(-t / 0.07)
    ir = lowpass(ir, 4000, sr)
    ir /= np.sqrt(np.sum(ir ** 2)) + 1e-9
    L = 1 << int(np.ceil(np.log2(len(x) + n)))
    wet = np.fft.irfft(np.fft.rfft(x, L) * np.fft.rfft(ir, L), L)[: len(x) + n]
    y = np.zeros(len(x) + n)
    y[: len(x)] += x
    y += wet * 0.12
    # Stille am Anfang/Ende abschneiden
    a = np.where(np.abs(y) > 0.02)[0]
    y = y[max(0, a[0] - int(0.02 * sr)): a[-1] + int(0.15 * sr)]
    return y / (np.max(np.abs(y)) + 1e-9) * 0.95


def synth(piper, voices, style, speed, text):
    with tempfile.TemporaryDirectory() as td:
        out = os.path.join(td, "a.wav")
        if style == "n":
            cmd = [piper, "-m", os.path.join(voices, "de_DE-thorsten-high.onnx"), "-f", out, "--length-scale", str(speed)]
        else:
            ids = {"amused": 0, "angry": 1, "disgusted": 2, "drunk": 3, "neutral": 4, "sleepy": 5, "surprised": 6, "whisper": 7}
            cmd = [piper, "-m", os.path.join(voices, "de_DE-thorsten_emotional-medium.onnx"), "-f", out,
                   "--length-scale", str(speed), "-s", str(ids[style])]
        subprocess.run(cmd, input=text.encode(), check=True, capture_output=True)
        with wave.open(out) as w:
            sr = w.getframerate()
            x = np.frombuffer(w.readframes(w.getnframes()), dtype="<i2").astype(float) / 32768
    return x, sr


def save_ogg(path, x, sr):
    with tempfile.TemporaryDirectory() as td:
        tmp = os.path.join(td, "a.wav")
        with wave.open(tmp, "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(sr)
            w.writeframes((np.clip(x, -1, 1) * 32767).astype("<i2").tobytes())
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp, "-ar", "44100", "-c:a", "libvorbis", "-q:a", "6", path], check=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--voices", required=True)
    ap.add_argument("--piper", default="piper")
    args = ap.parse_args()
    os.makedirs(OUT, exist_ok=True)
    cues = {}
    for ver, lines in LINES.items():
        cues[ver] = []
        for i, (t0, style, speed, text) in enumerate(lines):
            x, sr = synth(args.piper, args.voices, style, speed, text)
            y = process(x, sr)
            name = f"{ver}_{i + 1:02d}.ogg"
            save_ogg(os.path.join(OUT, name), y, sr)
            dur = len(y) / sr
            nxt = lines[i + 1][0] if i + 1 < len(lines) else LENGTH[ver]
            warn = "  <-- ZU LANG" if t0 + dur > nxt else ""
            print(f"{ver} {t0:5.2f}s +{dur:4.2f}s  {text}{warn}")
            cues[ver].append({"t": t0, "file": name, "dur": round(dur, 3), "text": text})
    with open(os.path.join(OUT, "cues.json"), "w", encoding="utf-8") as f:
        json.dump(cues, f, ensure_ascii=False, indent=1)


if __name__ == "__main__":
    main()
