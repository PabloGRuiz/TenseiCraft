"""Genera los packs de voz de la Voz del Mundo con el Estudio de voz de Charactia (Qwen3-TTS).

Uso (desde la raíz del mod):
    python voicepacks/generar_voces.py --muestras              # unas pocas líneas con varias voces, para elegir
    python voicepacks/generar_voces.py --idiomas es en ja      # todos los clips y los 3 packs
    python voicepacks/generar_voces.py --idiomas ja --solo confirmado unica_prefijo   # regenerar algunos
    python voicepacks/generar_voces.py --guion demonio --idiomas en ja   # las frases del demonio del grimorio

Cada pack lleva los dos guiones: la Voz del Mundo (tenseicraft:voz.<id>) y el demonio (tenseicraft:demonio.<id>).

Salida en voicepacks/build/: carpetas de cada pack y un .zip listo para la carpeta resourcepacks.
Minecraft solo reproduce Ogg Vorbis: cada WAV se recorta, se normaliza y se convierte con ffmpeg.
"""
from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

AQUI = Path(__file__).resolve().parent
CHARACTIA = Path(r"D:\Projects\Personal\Charactia")
sys.path.insert(0, str(CHARACTIA / "estudio-voz"))
from motor_voz import ErrorVoz, MotorVoz  # noqa: E402  (solo usa la biblioteca estándar)

BUILD = AQUI / "build"
PACK_FORMAT = 34  # Minecraft 1.21.1

IDIOMAS = {
    "es": {"qwen": "Spanish", "carpeta": "TenseiCraft-VozDelMundo-ES", "nombre": "Voz del Mundo (Español)"},
    "en": {"qwen": "English", "carpeta": "TenseiCraft-WorldVoice-EN", "nombre": "World Voice (English)"},
    "ja": {"qwen": "Japanese", "carpeta": "TenseiCraft-SekaiNoKoe-JA", "nombre": "世界の声 (日本語)"},
}
# Voz elegida por idioma (cámbiala tras escuchar las muestras)
VOZ_POR_IDIOMA = {"es": "serena", "en": "serena", "ja": "ono_anna"}
SEMILLA = 7
# Tono de la Voz del Mundo: una voz de sistema, serena y sin emoción. El modelo entiende mejor el inglés.
INSTRUCCION = ("Calm, solemn and emotionless, like an omniscient system voice announcing a message to the world. "
               "Clear diction, measured pace, no excitement.")
# Eco suave para que suene "desde todas partes". Vacío = sin eco.
FILTRO_ECO = "aecho=0.8:0.6:45|90:0.22|0.12"

# El demonio del grimorio antimagia: voz juvenil y rasposa, arrogante y burlona. Solo en inglés y japonés.
DEMONIO = {
    "archivo": "guion_demonio.json",
    "prefijo": "demonio",
    "idiomas": ["en", "ja"],
    "voz": {"en": "eric", "ja": "eric"},
    "campo": {"en": "voz_en", "ja": "voz_ja"},
    "instruccion": ("A young male demon with a raspy, slightly hoarse voice. Arrogant, mocking and amused, "
                    "smirking as he speaks, as if toying with someone. Dark and intimate, not shouting."),
    # Un poco más grave y con un roce de distorsión, como si hablara desde dentro del libro
    "filtro": "asetrate=44100*0.94,aresample=44100,atempo=1.064,acrusher=bits=12:mix=0.12,aecho=0.6:0.4:22:0.15",
}

MUESTRA_IDS = ["analizando_alma", "revelacion_depredador_vacio", "senda_guardian"]
MUESTRA_VOCES = {"es": ["serena", "vivian", "sohee"], "en": ["serena", "vivian", "sohee"],
                 "ja": ["ono_anna", "serena", "vivian"]}


def cargar_guion() -> list[dict]:
    datos = json.loads((AQUI / "guion_voz_del_mundo.json").read_text(encoding="utf-8"))
    return datos["lineas"]


def cargar_demonio() -> list[dict]:
    datos = json.loads((AQUI / DEMONIO["archivo"]).read_text(encoding="utf-8"))
    return datos["lineas"]


def a_ogg(wav: bytes, destino: Path, eco: bool, filtro_extra: str | None = None):
    filtros = [
        # Recorta silencio al inicio y al final
        "silenceremove=start_periods=1:start_threshold=-50dB:start_silence=0.05",
        "areverse",
        "silenceremove=start_periods=1:start_threshold=-50dB:start_silence=0.12",
        "areverse",
    ]
    if filtro_extra:
        filtros.append(filtro_extra)
    elif eco and FILTRO_ECO:
        filtros.append(FILTRO_ECO)
    filtros.append("loudnorm=I=-16:TP=-1.5:LRA=11")
    destino.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as t:
        t.write(wav)
        origen = t.name
    try:
        subprocess.run(["ffmpeg", "-v", "error", "-nostdin", "-y", "-i", origen, "-af", ",".join(filtros),
                        "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "5", str(destino)], check=True)
    finally:
        Path(origen).unlink(missing_ok=True)


def generar(motor: MotorVoz, texto: str, voz: str, idioma: str) -> bytes:
    return motor.con_humor(texto, voz, IDIOMAS[idioma]["qwen"], SEMILLA, INSTRUCCION)


def muestras(motor: MotorVoz, lineas: list[dict], idiomas: list[str], eco: bool):
    por_id = {l["id"]: l for l in lineas}
    salida = BUILD / "muestras"
    for idi in idiomas:
        for voz in MUESTRA_VOCES[idi]:
            for lid in MUESTRA_IDS:
                destino = salida / idi / voz / f"{lid}.ogg"
                print(f"[{idi}] {voz}: {lid}")
                a_ogg(generar(motor, por_id[lid][idi], voz, idi), destino, eco)
    print(f"\nMuestras en {salida}")


def escribir_pack(idi: str, lineas: list[dict]):
    info = IDIOMAS[idi]
    raiz = BUILD / info["carpeta"]
    (raiz / "pack.mcmeta").write_text(json.dumps({"pack": {
        "pack_format": PACK_FORMAT,
        "description": f"§5TenseiCraft§r · {info['nombre']}",
    }}, ensure_ascii=False, indent=2), encoding="utf-8")
    sonidos = {}
    for prefijo, guion in (("voz", lineas), (DEMONIO["prefijo"], cargar_demonio())):
        for l in guion:
            if (raiz / "assets" / "tenseicraft" / "sounds" / prefijo / f"{l['id']}.ogg").exists():
                # replace: true sustituye el sonido de respaldo que trae el mod
                sonidos[f"{prefijo}.{l['id']}"] = {"replace": True,
                                                   "sounds": [{"name": f"tenseicraft:{prefijo}/{l['id']}", "stream": False}]}
    ruta = raiz / "assets" / "tenseicraft" / "sounds.json"
    ruta.parent.mkdir(parents=True, exist_ok=True)
    ruta.write_text(json.dumps(sonidos, ensure_ascii=False, indent=2), encoding="utf-8")
    icono = AQUI / "pack.png"
    if icono.exists():
        shutil.copy(icono, raiz / "pack.png")
    zip_ruta = BUILD / f"{info['carpeta']}.zip"
    with zipfile.ZipFile(zip_ruta, "w", zipfile.ZIP_DEFLATED) as z:
        for archivo in sorted(raiz.rglob("*")):
            if archivo.is_file():
                z.write(archivo, archivo.relative_to(raiz).as_posix())
    print(f"Pack listo: {zip_ruta} ({len(sonidos)} clips, {zip_ruta.stat().st_size / 1024:.0f} KB)")


def packs(motor: MotorVoz, lineas: list[dict], idiomas: list[str], solo: list[str] | None, eco: bool):
    for idi in idiomas:
        voz = VOZ_POR_IDIOMA[idi]
        carpeta = BUILD / IDIOMAS[idi]["carpeta"] / "assets" / "tenseicraft" / "sounds" / "voz"
        elegidas = [l for l in lineas if not solo or l["id"] in solo]
        for n, l in enumerate(elegidas, 1):
            print(f"[{idi}] {n}/{len(elegidas)} {l['id']}: {l[idi]}")
            a_ogg(generar(motor, l[idi], voz, idi), carpeta / f"{l['id']}.ogg", eco)
        escribir_pack(idi, lineas)


def packs_demonio(motor: MotorVoz, lineas_mundo: list[dict], idiomas: list[str], solo: list[str] | None):
    guion = cargar_demonio()
    for idi in idiomas:
        if idi not in DEMONIO["idiomas"]:
            print(f"[{idi}] el demonio solo habla en {', '.join(DEMONIO['idiomas'])}: se omite")
            continue
        voz = DEMONIO["voz"][idi]
        carpeta = BUILD / IDIOMAS[idi]["carpeta"] / "assets" / "tenseicraft" / "sounds" / DEMONIO["prefijo"]
        elegidas = [l for l in guion if not solo or l["id"] in solo]
        for n, l in enumerate(elegidas, 1):
            texto = l[DEMONIO["campo"][idi]]
            instruccion = l.get("instruccion", DEMONIO["instruccion"])
            print(f"[{idi}] demonio {n}/{len(elegidas)} {l['id']}: {texto}")
            wav = motor.con_humor(texto, voz, IDIOMAS[idi]["qwen"], SEMILLA, instruccion)
            a_ogg(wav, carpeta / f"{l['id']}.ogg", False, DEMONIO["filtro"])
        escribir_pack(idi, lineas_mundo)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--idiomas", nargs="+", choices=list(IDIOMAS), default=list(IDIOMAS))
    p.add_argument("--muestras", action="store_true", help="Solo unas líneas con varias voces, para elegir")
    p.add_argument("--solo", nargs="+", help="Regenera solo estos ids")
    p.add_argument("--sin-eco", action="store_true")
    p.add_argument("--guion", choices=["mundo", "demonio"], default="mundo",
                   help="Qué frases generar: la Voz del Mundo (por defecto) o el demonio del grimorio")
    args = p.parse_args()

    lineas = cargar_guion()
    motor = MotorVoz()
    try:
        if args.muestras:
            muestras(motor, lineas, args.idiomas, not args.sin_eco)
        elif args.guion == "demonio":
            packs_demonio(motor, lineas, args.idiomas, args.solo)
        else:
            packs(motor, lineas, args.idiomas, args.solo, not args.sin_eco)
    except ErrorVoz as e:
        sys.exit(f"Error del motor de voz: {e}")
    finally:
        motor.cerrar()


if __name__ == "__main__":
    main()
