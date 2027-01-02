# MEMORY.md — Diario de Estudio
Memoria del proyecto entre sesiones. Máximo ~50 líneas: resume o elimina lo que ya no
aporte. Reglas de trabajo: ver `AGENTS.md`. Última actualización: 2027-01-02 (Claude).
## Estado actual
- v1.0.8 en `main`, todo commiteado y pusheado. CI de GitHub activo en cada push.
- Todo lo último tuvo una **prueba rápida** en el juego. Falta una partida larga (2-3 h) para sentir el gamefeel tras los últimos balances.
- Historia: Cap.1 (Despertar, Catacumbas 3 pisos con bloqueo D/C/B, Castillo del Culto, Rufus, audiencia divina rango A) y Cap.2 (Abismo por rezo, Coloso del Vacío, quest iLvl>100) codeados.
- **Cap.3 (Aureon) codeado, compila y el servidor dedicado arranca; sin probar en el juego.** `aureon/` (ejército, Halo, Diego, `AureonInvasionManager`, `SuperTrialManager`), `story/Chapter3Story` (6 quests `story_ch3_*`), rey en Polaris. Pruebas: `/tc test aureon start|diego|story|king|god|trial|rank_s|reset…`.
- Derrota ante Diego = **cinemática conjunta** (`aureon/DefeatCinematic`): el grupo entero tumbado (jugadores y compañeros NPC que los siguen), discurso, fundido y despertar en Vega con Jake, que manda a Polaris. El servidor lleva el ritmo; las frases pasan solas o cuando todos están listos. Prueba: `/tc test aureon scene`. Sin probar.
- **Forma Super** (`superform/`, rango S = Hazard, fuera de `AdventurerRank`): Fortaleza/Destreza/Espíritu ×5 tras el techo blando, no acumulable con otras formas, energía propia, 2 técnicas sagradas. Sin probar.
- **Pulido final (2027-01-02), todo compila y está en `main`; sin probar en el juego:**
  - Bugs: recontrato, compañeros que se perdían entre dimensiones (`party/CompanionTravel`), iLvl solo de equipo mejorable, objetivos de misión con dimensión. Exámenes del gremio con tope de vida por rango y 3 min por oleada.
  - Segadores (`story/ReaperInitiation`): espada sin nombre → nombre con 50 de afinidad → Redfox → despertar → emblema. Corte: la 2.ª prueba es un duelo no letal (Erika o caballero).
  - Stat **Daño** adaptable (`data/AdaptiveDamage`), magia más fuerte, armadura reforjada que reduce daño (`reforge/ArmorResistance`) y 6 nodos nuevos (`skills/PassiveSkillEffects`).
  - **Diálogos:** todos usan `client/gui/dialogue/DialogueBox`. Las opciones de NPC se declaran en `GuildNpcOptions` / `StoryNpcOptions`; con más de 6 se agrupan en submenús.
- Música de las pruebas de Tomper (*Giant Toy Awakening*) y Croaky (*Shadow Toad*) en bucle; Diego y la Super aún sin tema.
- Mundo: Vega en isla tropical. Altair (sur; Tomper, Croaky, Kaelen) y Polaris (este, Casa Nova); `CityHousing` en parcelas 16×16 con plantillas vanilla completas autocontenidas (sin fragmentos Jigsaw de CTOV). Aldeas remotas, senderos con carteles, cimientos/rechazo de laderas. Compatible con Lithosphere (y=512) y C2ME.
- Sistemas: rangos F–A, Hazard… Génesis (arriba de Hazard solo seres propios como Leo 10k HP + regen Fénix), escalado PvE por brecha de rango (sin PvP), iLvl (F15..A90), árbol 3 ramas, Diario unificado, Energía del Vacío + trabajadores 3 pasos, mecenas (Tomper/Croaky), Kaelen/Erika y contratados siguen a Catacumbas y renuevan con Bolsa Virtual, Bandidos solo en superficie.
- Reforja arcana para accesorios de Iron's Spells y de la Corte + 14 accesorios de Curios (`items/accessory`, texturas 16×16 + botón Encargo en Tomper/Croaky/Kaelen), sin probar en el juego.
- Tiendas de facción más anchas (340-440 px) con texto que se desplaza al pasar el mouse; `/tc grimoire affinity [valor | add n]`; tooltip de grimorios de Tomper/Croaky lee afinidad sincronizada.
- Peluches de Tomper reworkeados («Invocar Compañero Peluche»: Teddy tanque, Michi burst, Canelita buffer, Kermit sanador; 3 min, 30 s CD, tope 1/2/3/4 por rango y protector anti-repetidos), brazos y animaciones de Michi/Canelita/Kermit articulados (compila, sin probar), pivotes de alas de Mariposa Espiritual corregidos, curaciones propias + ISB integradas al Target de Party y `Alt + Scroll`.
- Arte: retratos pixel-art 84×84 de NPCs principales y 12 dioses; skins HD 128×128 para Alice, Jake, Erika, Megu, Alquimista, Mirai, Rufus, Maestro del Gremio y Kaelen; 5 íconos de hechizo de Tomper. Arte final del Cap.3 (skins, retratos, íconos), armaduras `voidsteel`/`ancient_metal` y skins HD de Reimu y Leo integrados.
## Decisiones (y por qué)
- Facciones en paralelo estilo Skyrim; todas convergen en el Abismo para abrir el mid game.
- **Mobs ajenos (vanilla y otros mods, jefes incluidos) tienen tope Hazard** (`ThreatAutoRanker.FOREIGN_MAX`, aplica a config, raros y Cataclysm). Calamidad+ queda para seres propios; cómo balancear esos rangos altos está sin definir.
- Aureon adora a un dios único homónimo, en teoría falso; el origen de su poder es misterio. Excusa: Astralis abre el Abismo; objetivo real: la reliquia de Altair, que Diego se lleva. Diego no se puede vencer en la invasión (nadie muere: cae a 1 de vida).
- El Halo baja el daño 80 %: se rompe con paradas perfectas, sombra/antimagia/armadura de Voidsteel completa, la Super o 45 s de aguante. La Super es independiente de la Forma de Avatar.
- NPCs nunca explican mecánicas (teclas, números): eso va en UI, toasts y tooltips. Textos con tú y neutros (Tomper con voseo), siempre en es+en.
- **No tocar ni reemplazar `textures/entity/npc/redfox.png`**: es una skin original del equipo.
- Magia de mecenas = bonus exclusivo (una por alma); elemento dormido hasta la Corte y cancela antimagia.
- El polvo arcano solo mejora hechizos de Iron's Spells. No se agregan mecánicas sin pedido: priorizar UI y pulido.
- Ciudades y aldeas se construyen desde plantillas sobre terreno aplanado (nunca flotan); estructuras ajenas bloqueadas en zonas de ciudad.
- Contratación de Townswoman (`hireAsWorker`) pausada a propósito: NO es código muerto. Pruebas de Alice/Redfox son no letales; NPCs en combate no abren diálogo.
- Música por IA local descartada (sí temas hechos en Flow); voces (EN/JP) y SFX locales sí. Publicación manual en Modrinth y CurseForge, MIT, créditos "Reselec y Tomper0".
- Daño se queda con ~70 % del daño que daban Fortaleza/Destreza/Espíritu; las partidas viejas reciben un reinicio de puntos gratis.
- La rival de la 2.ª prueba de la Corte es Erika. Tener espada ya no es ser Segador: usar `reaperOfficial`.
## Aprendizajes y errores a evitar
- Mover la cámara exige mixin (`CameraMixin`): `ComputeCameraAngles` solo gira. Tumbar jugadores: `setForcedPose(SLEEPING)` en servidor y en el cliente propio.
- `isNoAi()` no frena técnicas propias en `tick()`: salir antes a mano. La historia avanza antes de abrir cada cinemática, así ESC o desconexión no bloquean.
- Un jefe nuevo debe sumarse a `DivineHeraldManager.isInBossFight`, o el dios llama en plena pelea.
- Nunca dejar un jar de tenseicraft en `run/mods` (FML carga código viejo).
- Datos guardados en el ItemStack para tooltips quedan viejos: leer los datos sincronizados del jugador local (patrón `ClientAccess`).
- BlockEntity creada en worldgen no tiene level: `setText()` crashea chunks (cargar por NBT).
- Con Lithosphere los biomas son enormes: búsquedas de sitio con radio amplio y fallback sin océano.
- Common code con clases de cliente rompe el servidor dedicado: patrón de clase anidada `Client` en payloads.
- Cualquier NPC escalado (ej. examinadores del Gremio) debe fijar rango con `ThreatLevel.fixThreat`, o `ThreatAutoRanker` lo sube a Calamidad y lo vuelve inmune.
- Quests principales se sincronizan hasta la primera sin reclamar: registrar historia después de `main_08` y usar `failQuest` (no mutar mapa inmodificable).
- Al cambiar el builder de Catacumbas subir `FLOORS_VERSION`. Para cambios de mundo, probar siempre en un mundo nuevo.
- No colocar plantillas `ctov:village/.../house/` sueltas con `StructureTemplate`: en CTOV son fragmentos Jigsaw multipieza y quedan cortadas.
## Próximos pasos
1. **Playtest grande en mundo nuevo** (Lithosphere+C2ME+CTOV): Vega/Altair/Polaris, aldeas, carteles, cimientos, historia Cap.1-3, invasión con 2+ jugadores, Forma Super, mecenas, clases, trabajadores, Energía del Vacío, escalado PvE y UI. Revisar mixins.
   Después, prueba en servidor dedicado con varios jugadores.
2. Pendientes chicos:
   - **Mapa y puntos (Gemini):** íconos, editar, ocultar, lista por dimensión y compartir en el chat.
   - Retratos de Tomper, aventurero y trabajador (hoy sale su modelo 3D) e íconos de los 6 nodos nuevos.
   - Falta el nombre del rey.
   - Forma de Avatar: ruta revisada en código, nunca probada; no se activa si la Reliquia está en enfriamiento.
   - Decidir si borrar `PowerControlScreen` y `TownswomanLumberjackGoal` (sin uso).
3. Contenido pendiente:
   - Abismo fases 5, 7 y 8; retomar pociones (`ABYSSAL_WARD` sin uso); dificultad por zona; jefe Gran Conejo; rework de seguidores.
   - Tras el Cap.3: qué es la reliquia y la caída anunciada de Astralis.
   - Balance de los Threat Levels altos (Calamidad+): hoy los umbrales de `ThreatLevel` no suben en orden (Calamidad pide más vida que Desastre). Tras la partida larga, decidir si el autoasignador suma la etiqueta `c:bosses` y umbrales configurables.
4. Mejoras técnicas: smoke test worldgen, DataVersion en `PlayerRpgData`, ~51 literales a lang, validar paquetes, partir clases gigantes, limpiar cachés por semilla al cerrar server, config.
5. Publicar en Modrinth/CurseForge tras el playtest (subiendo versión en `gradle.properties` y `neoforge.mods.toml`).
