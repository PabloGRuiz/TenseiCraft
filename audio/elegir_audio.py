"""Recorta, normaliza y copia al mod los audios elegidos de audio/candidatos/.

Uso (con el Python del venv de ImagineAudioStudio, que trae numpy y soundfile):
    .venv/Scripts/python.exe audio/elegir_audio.py [--intro 1] [--quest_complete 1] [--quest_epic 2]

El número es la variante (1 = la primera en orden alfabético). Las melodías se cortan en el punto más
silencioso dentro de su ventana, para que terminen en una respiración natural, con un fundido final.
"""
from __future__ import annotations

import argparse
import subprocess
import tempfile
from pathlib import Path

import numpy as np
import soundfile as sf

AQUI = Path(__file__).resolve().parent
CAND = AQUI / "candidatos"
SOUNDS = AQUI.parent / "src/main/resources/assets/tenseicraft/sounds"

# id -> (carpeta destino, ventana de corte [s] o None, fundido de entrada, fundido de salida, LUFS)
PISTAS = {
    "intro": ("music/intro", None, 2.0, 5.0, -20),
    "quest_complete": ("music/quest_complete", (3.5, 6.0), 0.0, 0.8, -16),
    "quest_epic": ("music/quest_epic", (5.0, 8.5), 0.0, 1.2, -15),
}


def variantes(pid: str) -> list[Path]:
    return sorted((CAND / pid).glob("*.wav"))


def cortar(audio: np.ndarray, sr: int, ventana: tuple[float, float] | None, fade_in: float, fade_out: float) -> np.ndarray:
    mono = audio.mean(axis=1) if audio.ndim > 1 else audio
    frame = int(sr * 0.05)
    n = len(mono) // frame
    env = np.array([np.sqrt(np.mean(mono[i * frame:(i + 1) * frame] ** 2)) + 1e-9 for i in range(n)])
    db = 20 * np.log10(env / env.max())
    start = int(np.argmax(db > -40)) * frame
    audio = audio[start:]
    db = db[start // frame:]
    if ventana:
        lo, hi = (int(v * sr / frame) for v in ventana)
        hi = min(hi, len(db) - 1)
        corte = (lo + int(np.argmin(db[lo:hi + 1]))) * frame if hi > lo else len(audio)
        audio = audio[:corte]
    total = len(audio)
    curva = np.ones(total)
    fi, fo = int(fade_in * sr), int(fade_out * sr)
    if fi:
        curva[:fi] = np.linspace(0, 1, fi)
    if fo:
        curva[-fo:] *= np.linspace(1, 0, fo) ** 2
    return audio * (curva[:, None] if audio.ndim > 1 else curva)


def exportar(audio: np.ndarray, sr: int, destino: Path, lufs: int, mono: bool = False) -> float:
    destino.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        wav = Path(tmp) / "x.wav"
        sf.write(wav, audio, sr)
        cmd = ["ffmpeg", "-y", "-loglevel", "error", "-i", str(wav),
               "-af", f"loudnorm=I={lufs}:TP=-1.5:LRA=11", "-ar", "44100"]
        if mono:
            cmd += ["-ac", "1"]
        cmd += ["-c:a", "libvorbis", "-q:a", "5", str(destino)]
        subprocess.run(cmd, check=True)
    return len(audio) / sr


def main() -> None:
    ap = argparse.ArgumentParser()
    for pid in list(PISTAS) + ["intro_text"]:
        ap.add_argument(f"--{pid}", type=int, default=1)
    args = ap.parse_args()

    for pid, (dest, ventana, fi, fo, lufs) in PISTAS.items():
        vs = variantes(pid)
        if not vs:
            print(f"{pid}: sin candidatos")
            continue
        elegido = vs[min(getattr(args, pid), len(vs)) - 1]
        audio, sr = sf.read(elegido, always_2d=True)
        audio = cortar(audio, sr, ventana, fi, fo)
        dur = exportar(audio, sr, SOUNDS / f"{dest}.ogg", lufs)
        print(f"{pid}: {elegido.name} -> {dest}.ogg ({dur:.1f} s)")

    # Los destellos de la intro: todas las variantes, Minecraft elige una al azar
    for i, v in enumerate(variantes("intro_text")):
        audio, sr = sf.read(v, always_2d=True)
        audio = cortar(audio, sr, None, 0.0, 0.4)
        dur = exportar(audio, sr, SOUNDS / f"ui/intro_text_{i + 1}.ogg", -22, mono=True)
        print(f"intro_text: {v.name} -> ui/intro_text_{i + 1}.ogg ({dur:.1f} s)")


if __name__ == "__main__":
    main()
