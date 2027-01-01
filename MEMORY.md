# MEMORY.md — Diario de Estudio
Memoria del proyecto entre sesiones. Máximo ~50 líneas: resume o elimina lo que ya no
aporte. Reglas de trabajo: ver `AGENTS.md`. Última actualización: 2027-01-01 (Gemini).
## Estado actual
- v1.0.8 en `main`, todo commiteado y pusheado. CI de GitHub activo en cada push.
- Todo lo último tuvo una **prueba rápida** en el juego. Falta una partida larga (2-3 h) para sentir el gamefeel tras los últimos balances.
- Historia: Cap.1 (Despertar, Catacumbas 3 pisos con bloqueo D/C/B, Castillo del Culto, Rufus, audiencia divina rango A) y Cap.2 (Abismo por rezo, Coloso del Vacío, quest iLvl>100) codeados.
- Mundo: Vega en isla tropical. Altair (sur; Tomper, Croaky, Kaelen) y Polaris (este, Casa Nova); `CityHousing` en parcelas 16×16 con plantillas vanilla completas autocontenidas (sin fragmentos Jigsaw de CTOV). Aldeas remotas, senderos con carteles, cimientos/rechazo de laderas. Compatible con Lithosphere (y=512) y C2ME.
- Sistemas: rangos F–A, Hazard… Génesis (arriba de Hazard solo seres propios como Leo 10k HP + regen Fénix), escalado PvE por brecha de rango (sin PvP), iLvl (F15..A90), árbol 3 ramas, Diario unificado, diálogos NPC con 2 pestañas compactas, Energía del Vacío + trabajadores 3 pasos, mecenas (Tomper/Croaky), Kaelen/Erika y contratados siguen a Catacumbas y renuevan con Bolsa Virtual, Bandidos solo en superficie.
- Reforja arcana para accesorios de Iron's Spells y de la Corte + 14 accesorios de Curios (`items/accessory`, texturas 16×16 + botón Encargo en Tomper/Croaky/Kaelen), sin probar en el juego.
- Tiendas de facción más anchas (340-440 px) con texto que se desplaza al pasar el mouse; `/tc grimoire affinity [valor | add n]`; tooltip de grimorios de Tomper/Croaky lee afinidad sincronizada.
- Peluches de Tomper reworkeados («Invocar Compañero Peluche»: Teddy tanque, Michi burst, Canelita buffer, Kermit sanador; 3 min, 30 s CD, tope 1/2/3/4 por rango y protector anti-repetidos), pivotes de alas de Mariposa Espiritual corregidos, curaciones propias + ISB integradas al Target de Party y `Alt + Scroll`. Compila, sin probar.
- Arte: retratos pixel-art 84×84 de NPCs principales y 12 dioses; skins HD 128×128 para Alice, Jake, Erika, Megu, Alquimista, Mirai, Rufus, Maestro del Gremio y Kaelen; 5 íconos de hechizo de Tomper.
## Decisiones (y por qué)
- Facciones en paralelo estilo Skyrim; todas convergen en el Abismo para abrir el mid game.
- **Mobs ajenos (vanilla y otros mods, jefes incluidos) tienen tope Hazard** (`ThreatAutoRanker.FOREIGN_MAX`, aplica a config, raros y Cataclysm). Calamidad+ queda para seres propios; cómo balancear esos rangos altos está sin definir.
- NPCs nunca explican mecánicas (teclas, números): eso va en UI, toasts y tooltips. Textos con tú y neutros (Tomper con voseo), siempre en es+en.
- **No tocar ni reemplazar `textures/entity/npc/redfox.png`**: es una skin original del equipo.
- Magia de mecenas = bonus exclusivo (una por alma); elemento dormido hasta la Corte y cancela antimagia.
- El polvo arcano solo mejora hechizos de Iron's Spells. No se agregan mecánicas sin pedido: priorizar UI y pulido.
- Ciudades y aldeas se construyen desde plantillas sobre terreno aplanado (nunca flotan); estructuras ajenas bloqueadas en zonas de ciudad.
- Contratación de Townswoman (`hireAsWorker`) pausada a propósito: NO es código muerto. Pruebas de Alice/Redfox son no letales; NPCs en combate no abren diálogo.
- Música por IA descartada; voces (EN/JP) y SFX locales sí. Publicación manual en Modrinth y CurseForge, MIT, créditos "Reselec y Tomper0".
## Aprendizajes y errores a evitar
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
1. **Playtest grande en mundo nuevo** (Lithosphere+C2ME+CTOV): Vega/Altair/Polaris, aldeas, carteles, cimientos, historia Cap.1-2, mecenas, clases, trabajadores, Energía del Vacío, escalado PvE y UI. Revisar mixins.
2. Pendientes chicos:
   - Texturas de armadura `ancient_metal`/`voidsteel` son placeholders.
   - Skins HD pendientes: **Reimu** y **Leo** (y opcionalmente cultistas/genéricos).
   - Decidir si borrar `PowerControlScreen` y `TownswomanLumberjackGoal` (sin uso).
3. Contenido pendiente:
   - Abismo fases 5, 7 y 8; retomar pociones (`ABYSSAL_WARD` sin uso); dificultad por zona; jefe Gran Conejo; rework de seguidores.
   - Cap.2 Acto 3: tras vencer al Coloso, Jake avisa que el rey pide refuerzos porque **Altair está siendo invadida**. El gancho (`story_ch2_act3_kings_call`) está codeado; la invasión no.
   - Balance de los Threat Levels altos (Calamidad+): hoy los umbrales de `ThreatLevel` no suben en orden (Calamidad pide más vida que Desastre). Tras la partida larga, decidir si el autoasignador suma la etiqueta `c:bosses` y umbrales configurables.
4. Mejoras técnicas: smoke test worldgen, DataVersion en `PlayerRpgData`, ~51 literales a lang, validar paquetes, partir clases gigantes, limpiar cachés por semilla al cerrar server, config.
5. Publicar en Modrinth/CurseForge tras el playtest (subiendo versión en `gradle.properties` y `neoforge.mods.toml`).
