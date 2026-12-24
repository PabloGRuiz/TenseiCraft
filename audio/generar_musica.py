"""Genera la música y los efectos del mod con ImagineAudioStudio (ACE-Step 1.5 + Stable Audio 3).

Uso (con el Python del venv de ImagineAudioStudio):
    D:/Projects/Personal/ImagineAudioStudio/.venv/Scripts/python.exe audio/generar_musica.py [--solo id1,id2]

Deja todas las variantes en audio/candidatos/<id>/ para poder elegir; luego elegir_audio.py
recorta, normaliza y copia la elegida a src/main/resources/assets/tenseicraft/sounds/.
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

IAS = Path(r"D:/Projects/Personal/ImagineAudioStudio")
sys.path.insert(0, str(IAS))

from core.pipeline import AudioPipeline  # noqa: E402
from core.schemas import GenerationRequest  # noqa: E402

AQUI = Path(__file__).resolve().parent
CANDIDATOS = AQUI / "candidatos"

PISTAS = [
    {
        "id": "intro",
        "mode": "music",
        "prompt": "dark ambient fantasy soundtrack, ethereal female choir pads, soft celesta and harp, "
                  "deep warm drones, mysterious and melancholic, slow tempo, cinematic, gentle swell at the end, "
                  "no drums, no vocals lyrics",
        "duration": 42.0,
        "batch": 1,
        "seed": 1101,
    },
    {
        "id": "quest_complete",
        "mode": "music",
        "prompt": "short bright fantasy orchestral victory jingle, warm brass and strings, harp glissando, "
                  "jrpg quest complete fanfare, cheerful, clean ending",
        "duration": 10.0,
        "batch": 1,
        "seed": 2201,
    },
    {
        "id": "quest_epic",
        "mode": "music",
        "prompt": "epic heroic fantasy orchestral fanfare, choir, timpani hits, soaring brass, "
                  "jrpg rank up triumph, grand final chord",
        "duration": 10.0,
        "batch": 1,
        "seed": 3301,
    },
    {
        "id": "intro_text",
        "mode": "sfx",
        "prompt": "soft magical shimmer, crystal chimes sparkle, ethereal airy whoosh, gentle, fantasy UI",
        "negative": "loud, harsh, distortion, voice",
        "duration": 2.0,
        "batch": 3,
        "seed": 4401,
    },
]


def main() -> None:
    import logging
    logging.basicConfig(filename=str(AQUI / "ias_debug.log"), level=logging.DEBUG, encoding="utf-8",
                        format="%(asctime)s [%(levelname)s] %(name)s: %(message)s")
    ap = argparse.ArgumentParser()
    ap.add_argument("--solo", default="", help="ids separados por coma")
    args = ap.parse_args()
    solo = {s for s in args.solo.split(",") if s}

    pipe = AudioPipeline(lambda v, m: print(f"  [{v:5.1%}] {m}", flush=True))
    print("Hardware:", pipe.get_hardware_status(), flush=True)
    resumen = {}
    # Primero los SFX y luego la música: así cada modelo se carga una sola vez
    for pista in sorted(PISTAS, key=lambda p: (p["mode"] != "sfx", p["duration"])):
        if solo and pista["id"] not in solo:
            continue
        out = CANDIDATOS / pista["id"]
        out.mkdir(parents=True, exist_ok=True)
        print(f"== {pista['id']} ({pista['mode']}, {pista['duration']} s x{pista['batch']})", flush=True)
        req = GenerationRequest(
            mode=pista["mode"],
            prompt=pista["prompt"],
            negative_prompt=pista.get("negative", ""),
            duration_sec=pista["duration"],
            batch_size=pista["batch"],
            seed=pista["seed"],
            output_format="wav",
            normalize_audio=True,
            trim_silence=pista["mode"] == "sfx",
            output_dir=str(out),
        )
        assets = pipe.generate(req)
        resumen[pista["id"]] = [{"file": a.file_path, "dur": a.duration_sec, "seed": a.seed_used} for a in assets]
        print(json.dumps(resumen[pista["id"]], indent=1), flush=True)
    pipe.unload_models()
    (CANDIDATOS / "resumen.json").write_text(json.dumps(resumen, indent=2), encoding="utf-8")
    print("LISTO", flush=True)


if __name__ == "__main__":
    main()
