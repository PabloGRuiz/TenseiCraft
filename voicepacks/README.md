# Packs de voz de la Voz del Mundo

Paquetes de recursos opcionales que le dan voz a la Voz del Mundo, en tres idiomas:

| Pack | Idioma |
| --- | --- |
| `TenseiCraft-VozDelMundo-ES.zip` | Español |
| `TenseiCraft-WorldVoice-EN.zip` | Inglés |
| `TenseiCraft-SekaiNoKoe-JA.zip` | Japonés |

Sin un pack, el mod muestra el texto en pantalla y toca un sonido suave de respaldo. Con un pack activo, cada evento `tenseicraft:voz.<id>` reproduce la voz grabada; el idioma del texto en pantalla sigue al idioma del juego.

## Archivos

- `guion_voz_del_mundo.json`: las 39 frases, cada una completa en un solo clip, con su id, en qué momento suena y el texto en español, inglés y japonés.
- `guion_demonio.json`: las frases del demonio que habita el grimorio antimagia (`tenseicraft:demonio.<id>`). Tienen el texto en pantalla en español e inglés y la frase grabada en inglés y japonés. El demonio solo tiene voz en los packs inglés y japonés.
- `generar_voces.py`: genera las voces con el Estudio de voz de Charactia (Qwen3-TTS), las convierte a Ogg Vorbis y arma los packs.
- `pack.png` (opcional): ícono de 128×128 que se copia a los tres packs.

## Generar

Requiere el Estudio de voz en `D:\Projects\Personal\Charactia` (modelos y `tts-server.exe`) y ffmpeg en el PATH. Desde la raíz del mod:

```
python voicepacks/generar_voces.py                            # los 3 packs completos
python voicepacks/generar_voces.py --idiomas ja               # solo el pack japonés
python voicepacks/generar_voces.py --idiomas es --solo confirmado aviso   # regenerar algunas frases
python voicepacks/generar_voces.py --guion demonio --idiomas en ja       # las frases del demonio
```

La voz de cada idioma, el tono (instrucción) y el eco se cambian al principio de `generar_voces.py` (`VOZ_POR_IDIOMA`, `INSTRUCCION`, `FILTRO_ECO`). Con `--sin-eco` se generan sin eco. La voz del demonio (Eric, juvenil y rasposa, algo más grave y con un leve roce) se cambia en `DEMONIO`. Cada pack siempre lleva los dos guiones con los clips que ya estén generados.

Todo lo generado queda en `voicepacks/build/`, que no se sube a git. Los packs publicados (inglés y japonés) se copian a `resourcepacks/` en la raíz del repo.

## Instalar

Copiar el `.zip` a la carpeta `resourcepacks` de Minecraft y activarlo en Opciones → Paquetes de recursos. En un servidor, cada jugador elige su pack: solo lo escucha quien lo tiene activo.
