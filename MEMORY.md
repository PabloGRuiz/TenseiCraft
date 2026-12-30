# MEMORY.md — Diario de Estudio
Memoria del proyecto entre sesiones. Máximo ~50 líneas: resume o elimina lo que ya no
aporte. Reglas de trabajo: ver `AGENTS.md`. Última actualización: 2026-12-30 (Claude).
## Estado actual
- v1.0.8 en `main` (último `c844aaf`), todo commiteado y pusheado. CI de GitHub activo en cada push.
- **Casi nada de v1.0.7 en adelante está probado en el juego.** Lo único confirmado: World Voice y el trazado de Altair/Polaris.
- Historia: Cap.1 (Despertar, Catacumbas de Vega, Castillo del Culto, audiencia divina rango A) y Cap.2 (Abismo, Coloso del Vacío como jefe de historia, quest iLvl>100) codeados.
- Mundo: Vega en isla tropical. Altair (sur: Tomper, Croaky, Kaelen) y Polaris (este, capital con castillo de la Casa Nova).
  Aldeas remotas (1 cada ~1500 bloques, casas vanilla/CTOV). Senderos de tierra con carteles propios. Cimientos y rechazo de laderas
  para estructuras ajenas. Compatible con Lithosphere (y=512) y C2ME (multihilo).
- Sistemas: rangos F–A + iLvl (F15..A90, +50 tras A), árbol de habilidades (H) con Sendas/Únicas/Facción, clases de aventureros, Gates en grilla,
  Energía del Vacío, trabajadores con nivel 1-90, mecenas (Tomper/Croaky) con arenas propias, antimagia con demonio, Corte + Erika.
## Decisiones (y por qué)
- Facciones en paralelo estilo Skyrim; todas convergen en el Abismo para abrir el mid game.
- NPCs nunca explican mecánicas (teclas, números): eso va en UI, toasts y tooltips. El jugador quiere mundo, no manual.
- Textos con tú y neutros en género; Tomper con voseo. Todo texto en lang es+en.
- Magia de mecenas = bonus exclusivo (una por alma). El elemento queda dormido hasta la Corte y cancela el destino antimagia.
- El polvo arcano solo mejora hechizos de Iron's Spells. No se agregan mecánicas nuevas sin pedido: se prioriza ordenar la UI.
- Ciudades y aldeas las construimos nosotros desde plantillas sobre terreno aplanado: nunca flotan.
- Las estructuras ajenas se bloquean dentro de las zonas de ciudad.
- Contratación de Townswoman (`hireAsWorker`) pausada a propósito: NO es código muerto.
- Música por IA descartada (muy lenta); voces (inglés y japonés) y SFX locales sí.
- Publicación: Modrinth y luego CurseForge, a mano, licencia MIT, créditos "Reselec y Tomper0".
## Aprendizajes y errores a evitar
- Un jar de tenseicraft en `run/mods` hace que el juego cargue código viejo. Nunca dejarlo ahí.
- Una BlockEntity creada durante el worldgen no tiene level: `setText()` de carteles crashea chunks. Cargarla por NBT.
- Las estructuras eligen su altura antes de nuestro aplanado: por eso las construimos nosotros.
- Con Lithosphere los biomas son enormes: búsquedas de sitio con radio amplio y fallback que no caiga al océano.
- Common code con clases de cliente rompe el servidor dedicado: patrón de clase anidada `Client` en los payloads.
- Los diagnósticos del IDE quedan viejos tras ediciones por script: confiar en el disco o en Gradle.
- Las quests principales se sincronizan hasta la primera sin reclamar: registrar las de historia después de main_08.
- Al cambiar el builder de las Catacumbas hay que subir `FLOORS_VERSION`. Para cambios de mundo, probar en un mundo nuevo.
## Próximos pasos
1. **Playtest grande en mundo nuevo** (Lithosphere+C2ME+CTOV): Vega/Altair/Polaris, aldeas remotas, carteles, cimientos,
   historia Cap.1-2, mecenas, clases, trabajadores, Energía del Vacío, UI. Revisar que los mixins apliquen.
2. Pendientes chicos:
   - Energía del Vacío: loot tables de los 5 bloques; textos fijos en español ("Sin energía") pasarlos a lang.
   - Falta `logo.png` (lo pide mods.toml). Texturas de armadura ancient_metal/voidsteel siguen siendo placeholders.
   - Decidir si se borran `PowerControlScreen` y `TownswomanLumberjackGoal` (sin uso).
3. Contenido pendiente:
   - Abismo fases 5, 7 y 8; volver a traer las pociones (ABYSSAL_WARD registrado sin uso).
   - Dificultad por zona (biomas hostiles +1-2 rangos), jefe Gran Conejo, rework de seguidores (personalidad, ánimo, memoria).
   - Cap.2 Acto 3: ataque a ciudad cercana y llamado del rey. La invasión de Aureon es posterior.
4. Mejoras técnicas propuestas: smoke test de worldgen, DataVersion en PlayerRpgData, ~51 literales a lang,
   validar paquetes, partir clases gigantes, limpiar mapas estáticos por semilla al cerrar el server, opciones de config.
5. Publicar en Modrinth/CurseForge cuando el playtest pase (con subida de versión en gradle.properties y mods.toml).
