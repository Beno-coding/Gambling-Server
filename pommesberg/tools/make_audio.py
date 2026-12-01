#!/usr/bin/env python3
"""Erzeugt Musik und Soundeffekte für Pommesberg (nur numpy + ffmpeg).

    python3 tools/make_audio.py           # schreibt nach sounds/

Alles ist synthetisch und damit frei verwendbar. Später gern gegen echte
Aufnahmen tauschen, die Dateinamen müssen nur gleich bleiben.
"""
import os
import subprocess
import sys
import wave

import numpy as np

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "sounds")
rng = np.random.default_rng(1234)

NOTE = {"C": 0, "C#": 1, "D": 2, "D#": 3, "E": 4, "F": 5, "F#": 6, "G": 7, "G#": 8, "A": 9, "A#": 10, "B": 11}


def hz(name):
    """'A4' -> 440"""
    n, o = name[:-1], int(name[-1])
    return 440.0 * 2 ** ((NOTE[n] + 12 * (o + 1) - 69) / 12)


def tt(dur):
    return np.arange(int(dur * SR)) / SR


def lowpass(x, fc, order=2):
    if len(x) < 4:
        return x
    n = 1 << int(np.ceil(np.log2(len(x) * 2)))
    X = np.fft.rfft(x, n)
    f = np.fft.rfftfreq(n, 1 / SR)
    X *= 1 / (1 + (f / max(fc, 1)) ** (2 * order)) ** 0.5
    return np.fft.irfft(X, n)[: len(x)]


def highpass(x, fc):
    return x - lowpass(x, fc, 2)


def saw(f, t, phase=0.0):
    return 2 * ((f * t + phase) % 1.0) - 1


def square(f, t, duty=0.5):
    return np.where((f * t) % 1.0 < duty, 1.0, -1.0)


def env(t, a=0.005, d=0.2, s=0.0, r=0.05, dur=None):
    dur = dur if dur is not None else t[-1] if len(t) else 0
    e = np.where(t < a, t / a, s + (1 - s) * np.exp(-(t - a) / max(d, 1e-4)))
    rel = np.clip((dur - t) / max(r, 1e-4), 0, 1)
    return e * rel


# ---------------- Instrumente ----------------
def kick(vol=1.0, hard=False):
    t = tt(0.45)
    f = 45 + 125 * np.exp(-t / (0.03 if hard else 0.045))
    ph = 2 * np.pi * np.cumsum(f) / SR
    x = np.sin(ph) * np.exp(-t / (0.22 if hard else 0.16))
    click = rng.standard_normal(len(t)) * np.exp(-t / 0.003) * 0.4
    x = np.tanh((x + click) * (2.2 if hard else 1.5))
    return x * vol


def snare(vol=1.0):
    t = tt(0.3)
    n = highpass(rng.standard_normal(len(t)), 1500) * np.exp(-t / 0.07)
    tone = np.sin(2 * np.pi * 190 * t) * np.exp(-t / 0.05)
    return np.tanh((n * 0.7 + tone * 0.8) * 1.4) * vol


def clap(vol=1.0):
    t = tt(0.35)
    n = highpass(rng.standard_normal(len(t)), 900)
    e = np.zeros_like(t)
    for o in (0, 0.011, 0.022):
        e += np.where(t >= o, np.exp(-(t - o) / 0.012), 0)
    e += np.where(t >= 0.03, np.exp(-(t - 0.03) / 0.09), 0) * 0.6
    return lowpass(n * e, 6000) * vol


def hat(open_=False, vol=1.0):
    t = tt(0.18 if open_ else 0.05)
    n = highpass(rng.standard_normal(len(t)), 7000)
    return n * np.exp(-t / (0.06 if open_ else 0.012)) * vol


def bass(f, dur, vol=1.0, fc=700, grit=1.0):
    t = tt(dur)
    x = saw(f, t) * 0.7 + saw(f * 1.005, t) * 0.5 + np.sin(2 * np.pi * f / 2 * t) * 0.6
    x = lowpass(x, fc, 2)
    x = np.tanh(x * 1.6 * grit)
    return x * env(t, 0.004, dur * 0.8, 0.6, 0.03, dur) * vol


def pluck(freqs, dur, vol=1.0, fc=2400):
    t = tt(dur)
    x = sum(saw(f, t, rng.random()) + 0.6 * square(f * 2, t, 0.3) * 0.3 for f in freqs)
    x = lowpass(x, fc, 1)
    return x * env(t, 0.003, 0.12, 0.0, 0.03, dur) * vol / len(freqs)


def lead(f, dur, vol=1.0, vib=0.006, fc=3500, kind="square"):
    t = tt(dur)
    fm = f * (1 + vib * np.sin(2 * np.pi * 5.5 * t) * np.clip(t / 0.15, 0, 1))
    ph = np.cumsum(fm) / SR
    if kind == "square":
        x = np.where(ph % 1 < 0.5, 1.0, -1.0) * 0.6 + (2 * ((ph * 1.003) % 1) - 1) * 0.4
    else:
        x = 2 * (ph % 1) - 1
    x = lowpass(x, fc, 1)
    return x * env(t, 0.01, 0.25, 0.55, 0.04, dur) * vol


def pad(freqs, dur, vol=1.0, fc=1400):
    t = tt(dur)
    x = np.zeros_like(t)
    for f in freqs:
        for d in (-0.006, 0, 0.007):
            x += saw(f * (1 + d), t, rng.random())
    x = lowpass(x, fc, 1) / (len(freqs) * 3)
    a = np.clip(t / 0.4, 0, 1) * np.clip((dur - t) / 0.5, 0, 1)
    return x * a * vol


def riser(dur, vol=1.0):
    t = tt(dur)
    n = rng.standard_normal(len(t))
    out = np.zeros_like(t)
    seg = int(SR * 0.05)
    for i in range(0, len(t), seg):
        k = i / len(t)
        out[i : i + seg] = lowpass(highpass(n[i : i + seg], 300 + 4000 * k), 1500 + 9000 * k, 1)
    sweep = np.sin(2 * np.pi * np.cumsum(200 + 1600 * (t / dur) ** 2) / SR) * 0.25
    return (out * 0.8 + sweep) * (t / dur) ** 2 * vol


def boom(vol=1.0, dur=2.2):
    t = tt(dur)
    f = 32 + 90 * np.exp(-t / 0.08)
    x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.7)
    n = lowpass(rng.standard_normal(len(t)), 1800) * np.exp(-t / 0.25) * 0.6
    sub = np.sin(2 * np.pi * 40 * t) * np.exp(-t / 1.1) * 0.5
    return np.tanh((x + n + sub) * 2.0) * vol


def siren(dur, vol=1.0):
    t = tt(dur)
    f = 700 + 350 * np.sin(2 * np.pi * 1.2 * t)
    x = np.sign(np.sin(2 * np.pi * np.cumsum(f) / SR)) * 0.5
    return lowpass(x, 2500) * vol


def reverb(x, secs=1.2, mix=0.25, damp=3500):
    n = int(secs * SR)
    t = np.arange(n) / SR
    ir = rng.standard_normal(n) * np.exp(-t / (secs / 5))
    ir = lowpass(ir, damp)
    ir /= np.sqrt(np.sum(ir ** 2)) + 1e-9
    L = 1 << int(np.ceil(np.log2(len(x) + n)))
    y = np.fft.irfft(np.fft.rfft(x, L) * np.fft.rfft(ir, L), L)[: len(x) + n]
    out = np.zeros(len(x) + n)
    out[: len(x)] += x * (1 - mix)
    out += y * mix
    return out


class Track:
    def __init__(self, seconds):
        self.n = int(seconds * SR) + SR * 3
        self.bus = {k: np.zeros(self.n) for k in ("drums", "bass", "music", "fx")}
        self.kicks = []

    def add(self, bus, sig, at):
        i = int(at * SR)
        if i >= self.n:
            return
        j = min(self.n, i + len(sig))
        self.bus[bus][i:j] += sig[: j - i]

    def kick(self, at, vol=1.0, hard=False):
        self.add("drums", kick(vol, hard), at)
        self.kicks.append(at)

    def mix(self, seconds, loop=False, verb=0.22):
        duck = np.ones(self.n)
        for k in self.kicks:
            i = int(k * SR)
            m = min(self.n - i, int(0.25 * SR))
            if m > 0:
                duck[i : i + m] = np.minimum(duck[i : i + m], 0.35 + 0.65 * (np.arange(m) / m) ** 0.6)
        music = reverb(self.bus["music"] * duck, 1.4, verb)[: self.n]
        bassb = self.bus["bass"] * duck
        drums = reverb(self.bus["drums"], 0.6, 0.08)[: self.n]
        fx = reverb(self.bus["fx"], 1.8, 0.25)[: self.n]
        x = drums * 0.9 + bassb * 0.8 + music * 0.75 + fx * 0.9
        L = int(seconds * SR)
        if loop:
            tail = x[L:]
            x = x[:L].copy()
            x[: len(tail)] += tail[: L]
        else:
            x = x[:L]
        x = np.tanh(x * 1.1) * 0.92
        x /= max(1e-9, np.max(np.abs(x))) / 0.89
        return x


# ---------------- Muster ----------------
def chord(root, kind="maj", octave=4):
    base = hz(root + str(octave))
    iv = {"maj": [0, 4, 7], "min": [0, 3, 7], "7": [0, 4, 7, 10]}[kind]
    return [base * 2 ** (i / 12) for i in iv]


DAY_PROG = [("C", "maj"), ("A", "min"), ("F", "maj"), ("G", "maj")]
DAY_MEL = [  # (16tel-Schritt, Note, Länge in 16teln) pro 2 Takte
    (0, "E5", 2), (2, "G5", 2), (4, "A5", 3), (8, "G5", 2), (10, "E5", 2), (12, "D5", 4),
    (16, "C5", 2), (18, "D5", 2), (20, "E5", 3), (24, "G5", 2), (26, "A5", 2), (28, "C6", 4),
]
DAY_MEL_B = [
    (0, "A5", 2), (2, "G5", 2), (4, "E5", 2), (6, "G5", 2), (8, "A5", 4), (12, "C6", 4),
    (16, "D6", 3), (19, "C6", 1), (20, "A5", 2), (22, "G5", 2), (24, "E5", 4), (28, "G5", 4),
]
NIGHT_PROG = [("A", "min"), ("F", "maj"), ("C", "maj"), ("E", "maj")]
NIGHT_RIFF = [(0, "A4", 1), (2, "A4", 1), (3, "C5", 1), (4, "E5", 2), (6, "D5", 1), (7, "C5", 1),
              (8, "B4", 2), (10, "C5", 1), (11, "B4", 1), (12, "G#4", 2), (14, "E4", 2)]


def day_bar(tr, t0, bar, spb, full=True, lead_on=True, drums_on=True):
    s16 = spb / 4
    root, kind = DAY_PROG[bar % 4]
    if drums_on:
        for b in range(4):
            tr.kick(t0 + b * spb, 0.95)
            tr.add("drums", hat(True, 0.22), t0 + b * spb + spb / 2)
            tr.add("drums", hat(False, 0.12), t0 + b * spb + spb * 0.25)
            tr.add("drums", hat(False, 0.12), t0 + b * spb + spb * 0.75)
        tr.add("drums", clap(0.7), t0 + spb)
        tr.add("drums", clap(0.7), t0 + 3 * spb)
        if bar % 4 == 3:
            for k in range(4):
                tr.add("drums", snare(0.35 + 0.1 * k), t0 + 3 * spb + k * s16)
    f = hz(root + "2")
    pat = [1, 0, 2, 0, 0, 1, 0, 2, 1, 0, 2, 0, 3, 0, 2, 0]
    for i, p in enumerate(pat):
        if p:
            ff = f * (2 if p == 2 else (1.5 if p == 3 else 1))
            tr.add("bass", bass(ff, s16 * 1.6, 0.55, 900), t0 + i * s16)
    if full:
        ch = chord(root, kind, 4)
        for i in (2, 6, 10, 14):
            tr.add("music", pluck(ch, s16 * 1.5, 0.5), t0 + i * s16)
    if lead_on:
        mel = DAY_MEL if (bar // 4) % 2 == 0 else DAY_MEL_B
        half = (bar % 2) * 16
        for st, n, ln in mel:
            if half <= st < half + 16:
                tr.add("music", lead(hz(n), ln * s16 * 0.95, 0.32), t0 + (st - half) * s16)


def night_bar(tr, t0, bar, spb, lead_on=True, hard=True):
    s16 = spb / 4
    root, kind = NIGHT_PROG[bar % 4]
    for b in range(4):
        tr.kick(t0 + b * spb, 1.0, hard)
    for i in range(16):
        tr.add("drums", hat(i % 4 == 2, 0.16 if i % 2 else 0.09), t0 + i * s16)
    tr.add("drums", snare(0.85), t0 + spb)
    tr.add("drums", snare(0.85), t0 + 3 * spb)
    if bar % 4 == 3:
        for k in range(8):
            tr.add("drums", snare(0.25 + 0.08 * k), t0 + 2 * spb + k * s16)
    f = hz(root + "1")
    for i in range(16):
        if i % 2 == 0 or i in (7, 15):
            ff = f * (2 if i in (6, 14) else 1)
            tr.add("bass", bass(ff, s16 * 0.9, 0.7, 1300, 1.8), t0 + i * s16)
    tr.add("music", pad(chord(root, kind, 3), spb * 4, 0.55, 1100), t0)
    if lead_on:
        for st, n, ln in NIGHT_RIFF:
            tr.add("music", lead(hz(n) * (1 if bar % 2 == 0 else 1.0), ln * s16 * 0.9, 0.3, 0.01, 2800), t0 + st * s16)


def song_day():
    bpm = 118
    spb = 60 / bpm
    bars = 16
    L = bars * 4 * spb
    tr = Track(L)
    for b in range(bars):
        day_bar(tr, b * 4 * spb, b, spb, full=True, lead_on=b >= 4, drums_on=True)
    return tr.mix(L, loop=True)


def song_night():
    bpm = 140
    spb = 60 / bpm
    bars = 16
    L = bars * 4 * spb
    tr = Track(L)
    for b in range(bars):
        night_bar(tr, b * 4 * spb, b, spb, lead_on=b >= 4)
        if b % 8 == 0:
            tr.add("fx", siren(spb * 2, 0.12), b * 4 * spb)
    return tr.mix(L, loop=True)


def song_trailer():
    """120 BPM, 1 Takt = 2 s. Timing passt zu scripts/trailer.gd."""
    bpm = 120
    spb = 0.5
    bar = 2.0
    L = 50.0
    tr = Track(L)
    # 0–4 s: Intro, Herzschlag, Riser
    tr.add("music", pad(chord("A", "min", 3), 4.2, 0.5, 700), 0)
    for k in range(4):
        tr.kick(k * 1.0, 0.45)
        tr.kick(k * 1.0 + 0.22, 0.3)
    tr.add("fx", riser(4.0, 0.7), 0)
    # 4 s: BOOM, Tag-Groove 4–24 s (10 Takte)
    tr.add("fx", boom(1.0), 4.0)
    for b in range(10):
        t0 = 4 + b * bar
        day_bar(tr, t0, b, spb, full=True, lead_on=b >= 2, drums_on=True)
    tr.add("fx", riser(2.0, 0.5), 22.0)
    # 24–26 s: Stille, Alarm, Tick-Tack
    tr.add("fx", siren(2.0, 0.22), 24.0)
    for k in range(4):
        tr.add("drums", hat(False, 0.5), 24 + k * 0.5)
    # 26 s: BOOM, Nacht-Groove 26–40 s (7 Takte)
    tr.add("fx", boom(1.0), 26.0)
    for b in range(7):
        night_bar(tr, 26 + b * bar, b, spb, lead_on=b >= 1)
    tr.add("fx", riser(2.0, 0.6), 38.0)
    # 40–44 s: Triumph
    tr.add("fx", boom(0.8), 40.0)
    for b, (r, k) in enumerate([("C", "maj"), ("G", "maj")]):
        t0 = 40 + b * bar
        tr.add("music", pad(chord(r, k, 4) + [hz(r + "3")], bar, 0.8, 2500), t0)
        for i in range(4):
            tr.kick(t0 + i * spb, 0.9)
        tr.add("drums", clap(0.7), t0 + spb)
        tr.add("drums", clap(0.7), t0 + 3 * spb)
    for i, n in enumerate(["C5", "E5", "G5", "C6", "G5", "C6", "E6", "G6"]):
        tr.add("music", lead(hz(n), 0.45, 0.35, 0.004, 4000), 40 + i * 0.5)
    # 44–50 s: Logo-Schlag + Ausklang
    tr.add("fx", boom(1.0, 3.0), 44.0)
    tr.add("music", pad(chord("F", "maj", 3) + [hz("C5")], 2.0, 0.7, 1800), 44.0)
    tr.add("music", pad(chord("C", "maj", 3) + [hz("E5")], 4.0, 0.7, 1800), 46.0)
    tr.add("music", pluck(chord("C", "maj", 5), 1.5, 0.6), 47.0)
    x = tr.mix(L, loop=False)
    fade = np.clip((L - np.arange(len(x)) / SR) / 2.0, 0, 1)
    return x * fade


def song_tiktok():
    """120 BPM, 22 s. Timing passt zu scripts/trailer.gd (Version "tiktok")."""
    spb = 0.5
    L = 22.0
    tr = Track(L)
    tr.add("fx", boom(0.9), 0.0)
    for b in range(4):                      # 0–8 s Tag-Groove, sofort voll
        day_bar(tr, b * 2.0, b + 2, spb, full=True, lead_on=True, drums_on=True)
    for i in range(2):
        tr.kick(8.0 + i * 0.5, 0.9)
    tr.add("fx", riser(1.0, 0.5), 8.0)
    tr.add("fx", siren(2.0, 0.2), 9.0)      # 9–11 s Pause
    for k in range(4):
        tr.add("drums", hat(False, 0.5), 9.0 + k * 0.5)
    tr.add("fx", boom(1.0), 11.0)
    for b in range(3):                      # 11–17 s Nacht
        night_bar(tr, 11.0 + b * 2.0, b, spb, lead_on=True)
    tr.add("fx", riser(1.0, 0.6), 16.0)
    tr.add("fx", boom(0.8), 17.0)           # 17–19 s Triumph
    tr.add("music", pad(chord("C", "maj", 4) + [hz("C3")], 2.0, 0.8, 2500), 17.0)
    for i in range(4):
        tr.kick(17.0 + i * spb, 0.9)
    for i, n in enumerate(["C5", "E5", "G5", "C6"]):
        tr.add("music", lead(hz(n), 0.45, 0.35, 0.004, 4000), 17.0 + i * 0.5)
    tr.add("fx", boom(1.0, 3.0), 19.0)      # 19–22 s Logo
    tr.add("music", pad(chord("C", "maj", 3) + [hz("E5")], 3.0, 0.7, 1800), 19.0)
    tr.add("music", pluck(chord("C", "maj", 5), 1.5, 0.6), 20.0)
    x = tr.mix(L, loop=False)
    fade = np.clip((L - np.arange(len(x)) / SR) / 1.2, 0, 1)
    return x * fade


# ---------------- Effekte ----------------
def sfx_kaching():
    t = tt(0.9)
    x = np.zeros_like(t)
    for f, d in ((2637, 0.0), (3136, 0.07), (3951, 0.07)):
        tt_ = np.clip(t - d, 0, None)
        x += np.sin(2 * np.pi * f * tt_) * np.exp(-tt_ / 0.25) * (t >= d) * 0.4
        x += np.sin(2 * np.pi * f * 2.76 * tt_) * np.exp(-tt_ / 0.08) * (t >= d) * 0.15
    n = highpass(rng.standard_normal(len(t)), 3000) * np.exp(-t / 0.02) * 0.4
    return x + n


def sfx_coin():
    t = tt(0.25)
    return (np.sin(2 * np.pi * 1975 * t) * (t < 0.06) + np.sin(2 * np.pi * 2637 * t) * (t >= 0.06)) * np.exp(-t / 0.1) * 0.5


def sfx_whoosh():
    t = tt(0.5)
    n = rng.standard_normal(len(t))
    out = np.zeros_like(t)
    seg = int(SR * 0.025)
    for i in range(0, len(t), seg):
        k = i / len(t)
        out[i : i + seg] = lowpass(n[i : i + seg], 600 + 3500 * np.sin(np.pi * k), 1)
    return out * np.sin(np.pi * t / 0.5) * 0.9


def sfx_slam():
    return np.concatenate([boom(0.9, 0.9)]) * 0.9 + np.pad(snare(0.5), (0, int(0.9 * SR) - int(0.3 * SR)))


def sfx_door():
    t = tt(1.2)
    x = sum(np.sin(2 * np.pi * f * t) * np.exp(-t / dd) for f, dd in ((110, 0.4), (231, 0.25), (397, 0.18), (612, 0.12)))
    n = lowpass(rng.standard_normal(len(t)), 2500) * np.exp(-t / 0.05)
    return np.tanh((x * 0.5 + n) * 2) * 0.8


def sfx_pop():
    t = tt(0.3)
    n = lowpass(rng.standard_normal(len(t)), 5000) * np.exp(-t / 0.03)
    s = np.sin(2 * np.pi * np.cumsum(900 * np.exp(-t / 0.05) + 200) / SR) * np.exp(-t / 0.06)
    return (n * 0.6 + s * 0.6)


def sfx_vacuum():
    """2 s Schleife für den Sauger (Rauschen + Motor)."""
    t = tt(2.0)
    n = rng.standard_normal(len(t))
    air = lowpass(highpass(n, 400), 3500, 1) * 0.6
    motor = (saw(118, t) * 0.25 + np.sin(2 * np.pi * 236 * t) * 0.2) * (1 + 0.1 * np.sin(2 * np.pi * 7 * t))
    motor = lowpass(motor, 1200)
    whistle = np.sin(2 * np.pi * 1900 * t + 2 * np.sin(2 * np.pi * 3 * t)) * 0.03
    x = air + motor + whistle
    f = int(0.05 * SR)
    x[:f] = x[:f] * np.linspace(0, 1, f) + x[-f:] * np.linspace(1, 0, f)
    return x[: len(t) - f]


def sfx_hit():
    t = tt(0.35)
    x = np.sin(2 * np.pi * np.cumsum(70 + 200 * np.exp(-t / 0.03)) / SR) * np.exp(-t / 0.12)
    n = lowpass(rng.standard_normal(len(t)), 3000) * np.exp(-t / 0.04)
    return np.tanh((x + n * 0.8) * 2.5) * 0.8


def sfx_splat():
    t = tt(0.3)
    n = lowpass(rng.standard_normal(len(t)), 1200) * np.exp(-t / 0.06)
    return np.tanh(n * 3) * 0.6


def write_wav(path, x):
    x = np.clip(x, -1, 1)
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((x * 32767).astype("<i2").tobytes())


def write_ogg(path, x):
    tmp = path + ".tmp.wav"
    write_wav(tmp, x)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp, "-c:a", "libvorbis", "-q:a", "6", path], check=True)
    os.remove(tmp)


def main():
    os.makedirs(OUT, exist_ok=True)
    only = sys.argv[1:]
    jobs = {
        "music_day.ogg": song_day, "music_night.ogg": song_night, "trailer_music.ogg": song_trailer, "tiktok_music.ogg": song_tiktok,
    }
    sfx = {
        "kaching.wav": sfx_kaching, "coin.wav": sfx_coin, "whoosh.wav": sfx_whoosh, "slam.wav": sfx_slam,
        "door.wav": sfx_door, "pop.wav": sfx_pop, "vacuum.wav": sfx_vacuum, "hit.wav": sfx_hit,
        "splat.wav": sfx_splat, "boom.wav": lambda: boom(1.0, 2.5),
    }
    for name, fn in {**jobs, **sfx}.items():
        if only and name not in only:
            continue
        x = fn()
        p = os.path.join(OUT, name)
        (write_ogg if name.endswith(".ogg") else write_wav)(p, x)
        print(f"{name}: {len(x) / SR:.1f} s")


if __name__ == "__main__":
    main()
