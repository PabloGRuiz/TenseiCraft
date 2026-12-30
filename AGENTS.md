# AGENTS.md — TenseiCraft

Shared rules for every AI agent working on this repo (Claude Code, Gemini / Antigravity, or any other).
`CLAUDE.md` and `GEMINI.md` only point here: **this file is the single source of truth**. If a rule here
conflicts with what the maintainer says in a task, the task wins for that task; tell them if the rule
should change.

**Before starting any task, read [`MEMORY.md`](MEMORY.md)**: it is the project's shared diary (current
state, decisions and why, lessons learned, next steps). **When you finish, update it** (section 8).

## Rules that never break

1. **Only edit the files assigned to your task.**
2. **No literal player-facing text in Java**: every string goes to `es_es.json` + `en_us.json`.
3. **No client classes in common code**: the mod must start on a dedicated server.
4. **Don't change numbers of existing content** (damage, health, costs, XP, drops) without permission.
5. **Never build while the game is running, and never commit code that doesn't compile.**

Maintainers: **Reselec** and **Tomper0**. Credit them by these nicknames only, never by real names, and
never put personal details (emails, names, paths with user names) in code, commits, docs or requests to
external services. The only exception is the existing root package `com.pablo.tenseicraft`: it stays as
it is, so don't question it or rename it.

---

## 1. The project

TenseiCraft is an isekai RPG mod: Adventurer's Guild ranks, Paths (Sendas), spiritual swords, Court
magic and grimoires, companions and workers, the Abyss, star cities (Vega, Altair, Polaris), a main story
and epic bosses.

| | |
|---|---|
| Loader | NeoForge 21.1.x for Minecraft 1.21.1 |
| Language | Java 21 |
| Mod id / package | `tenseicraft` / `com.pablo.tenseicraft` |
| Required deps | Curios, Iron's Spells 'n Spellbooks, Lodestone |
| Optional deps | Better Combat, Patchouli, Jade, CTOV, Lithosphere (+ Lithostitched), C2ME |
| Version | `mod_version` in `gradle.properties` **and** `version=` in `META-INF/neoforge.mods.toml` — bump both together |
| License | MIT |

### Package map (`src/main/java/com/pablo/tenseicraft/`)

| Package | What lives there |
|---|---|
| `TenseiCraftMod` | Entry point, registries wiring, `LOGGER`, `MOD_ID` |
| `advancements` | Custom advancement triggers |
| `blocks` | Blocks (altar, generators, void cables, catacomb doors, wanted poster…) |
| `client` | **Client-only** code: screens, HUD, cinematics, renderers, VFX, input |
| `commands` | Admin/debug commands (stats, kits, balance report, tests) |
| `compat` | Optional-mod integration (Better Combat, Iron's Spells, Jade, Patchouli) |
| `config` | `RpgServerConfig` / `RpgClientConfig` (ModConfigSpec) |
| `court` | Court of Mages: Eclipse Order invasions, Erika duel, court progress |
| `data` | Player data (`PlayerRpgData` attachment), ranks, stats, factions, threat levels |
| `divine` | Gods/pantheon, astral dialogue, divine trials, shrines, errands |
| `economy` | Faction shops, currency helpers |
| `effects` | Mob effects |
| `energy` | Void Energy network and block entities |
| `entities` | NPCs (adventurers, companions, workers, story NPCs), their AI goals |
| `events` | Game-event handlers and spawners (combat, ambushes, dungeons, NPC spawns…) |
| `gate` | Dungeon gates and magic stones |
| `guild` | Adventurer's Guild: exams, ranking, arena, scaling, mineral tiers |
| `init` | DeferredRegisters: blocks, block entities, biomes, effects, particles, sounds |
| `items` | Items (grimoires, cards, relics, scrolls, swords…) |
| `magic` | Spells, anti-magic, grimoire demon, elemental reactions, beam clashes |
| `mixin` | Mixins (`tenseicraft.mixins.json`) — keep them minimal and documented |
| `mobs` | Mob ranks, scaling, enemy tactics AI, bosses, Vega breach |
| `network` | One `record …Payload` per packet + `ModNetworking` registration |
| `party` | Party system |
| `quests` | Quests, contracts, quest lines, patron favor quests |
| `reforge` | Item level (iLvl) and reforge upgrades |
| `skills` | Skill tree, Sendas, unique skills, faction techniques, World Voice |
| `social` | NPC relationships |
| `story` | Main story chapters, story conversations |
| `ui` | Shared UI categories / server-side UI helpers |
| `utils` | Small helpers |
| `worker` | Workers: trades (oficios), traits, progress, away simulation |
| `world` | Worldgen: cities (Altair, Polaris, Vega island), remote villages, trails, catacombs, arenas, structure foundations |

Resources: `assets/tenseicraft/` (lang, models, textures, sounds, particles, Patchouli) and
`data/tenseicraft/` (advancements, loot tables, recipes, structures, tags, worldgen, dimensions).

---

## 2. Working together (parallel agents)

The maintainers often run two agents at the same time on one working tree.

- **Each task comes with a file list. Only edit files on your list.** Never touch a file owned by the
  other agent, even to fix an obvious bug: report it instead.
- If your code needs something in a file you don't own (a method, a constant, a lang key), say so in
  your summary with the exact signature, or deliver it as a separate snippet / JSON for the owner to merge.
- Text content (dialogue, barks, item descriptions) may be delivered as JSON (`key → es / en`) for the
  owner of the lang files to merge.
- New self-contained packages and assets are ideal for a parallel agent: fewer shared files.
- **Ask before acting** when the task contradicts this file, the existing design or the other agent's work.

## 3. Building and testing

- Build: `./gradlew build` (Windows: `.\gradlew.bat build`). Run: `.\gradlew runClient`.
- **Any agent may run Gradle, one at a time.** Before running it:
  1. Make sure the other agent is not building or mid-edit on files the build depends on.
  2. Make sure the game is **not running** (no `java` process with `fml.modFolders` in its command line).
     Never kill the game yourself; ask.
- If you cannot build, check with the IDE Java diagnostics and say the build is pending.
  IDE diagnostics can be stale after edits made by scripts: confirm against the file on disk.
- **Never put a tenseicraft jar in `run/mods/`**: FML would load it instead of the current source.
  The distributable jar stays in `build/libs/`.
- Never accept the Minecraft EULA on the maintainers' behalf.
- CI (`.github/workflows/build.yml`) builds every push and PR to `main`. Keep it green.

## 4. Git

- Commits follow **Conventional Commits**: `feat(scope): …`, `fix(scope): …`, `refactor`, `chore`, `docs`,
  `ci`. Scope = package or system (`world`, `story`, `patrons`, `guild`, `magic`…). Subject in English.
- **Every commit must compile on its own.** Split big work into logical commits only if each one builds.
- Agents may **commit and push to `main` on their own once the build passes**, with these limits:
  - Stage files explicitly; never `git add -A` / `git add .`. Commit only the files of your task.
  - Don't commit while the other agent has uncompiled work in the same files.
  - Never commit `ux_audit.md`, `docs/` scratch files, `run/`, `build/`, jars or secrets.
  - No force-push, no history rewriting, no `--no-verify`.
- **Back up before bulk edits** (scripts, mass renames, regex replacements across files): copy the affected
  files to a scratch folder outside the repo first, and say where.

## 5. Code conventions

### Language
- Identifiers (classes, methods, fields): **English**.
- Comments, Javadoc and log messages: **Spanish**, as in the existing code.
- Log with `TenseiCraftMod.LOGGER` and a tag: `LOGGER.info("[CityZones] Sitio elegido en {} {}", x, z)`.
  No `System.out`. Don't log every tick.

### Structure
- Registration uses `DeferredRegister` (see `init/`, `data/ModAttachments`). Register new things in the
  matching `Mod*` class, not in random places.
- Per-player data lives in the `PlayerRpgData` attachment; per-world data in `SavedData`. When you add a
  saved field, give it a default so **old saves keep loading**, and never rename/remove NBT keys without a
  migration.
- Packets: one `record XxxPayload(...) implements CustomPacketPayload` in `network/`, with `TYPE`,
  `STREAM_CODEC` and `static handle(...)`, registered in `ModNetworking`. Name the direction in the Javadoc
  (`C->S` / `S->C`). Server handlers **validate** everything the client sends (distance, ownership,
  cooldowns, item in hand) and run inside `context.enqueueWork`.
- **Client/server split:** anything touching `net.minecraft.client`, screens, renderers or input goes in
  `client/` (or behind `Dist.CLIENT`). Common code must never load a client class — the mod must start on
  a dedicated server.
- Prefer extending an existing system over adding a parallel one. Read the neighbouring code first and
  match its style.
- Keep classes focused; when a class you are editing grows past ~1500 lines, propose a split instead of
  adding more.
- Mixins: only when there is no event or API for it. Target mojmap names, keep the injection small, and
  wrap risky logic in `try/catch` that logs once.

### World generation and performance
- Worldgen code must be **thread-safe** (C2ME generates chunks in parallel): no shared mutable state
  without synchronisation, use concurrent maps for caches, no `ServerLevel` access from worldgen threads.
- Must work with and without Lithosphere (world height up to y=512) and with vanilla terrain. Never assume
  fixed heights; use heightmaps.
- Never place blocks in the air (floating structures). Bound every loop.
- Block entities created during worldgen have no level: don't call methods that need one (load via NBT).
- Heavy work goes through tick queues, a few chunks per tick, never all at once.

### Optional mods
- Optional deps must stay optional: check `ModList.get().isLoaded(...)` and keep their code in `compat/`.
- Never bundle or copy code/assets from other mods (several are ARR).

## 6. Text, lang and writing

- **No literal player-facing text in Java.** Every string is a translatable key in
  `assets/tenseicraft/lang/es_es.json` **and** `en_us.json`, added in the same change. Keys follow
  `tenseicraft.<area>.<name>` (e.g. `tenseicraft.gui.…`, `tenseicraft.quest.…`, `tenseicraft.dialogue.…`).
- Lang files must stay valid JSON with the same key set in both languages.
- Spanish texts address the player with **tú**, and use **gender-neutral** phrasing for the player
  (avoid "bienvenido/a", "cansado", etc.; rephrase). Exception: **Tomper speaks with voseo** (vos, tenés).
- **NPCs never explain mechanics.** No keybinds, numbers, stat requirements, unlock rules or exclusivity
  warnings in NPC dialogue ("pulsa X", "necesitas 200 de maná", "si eliges esto no podrás…"). NPCs talk
  in-world (tasks, places, lore, ranks as social status). Mechanics go in system lines, tooltips, quest
  descriptions, toasts and advancements.
- Respect the established lore (factions run in parallel, Skyrim-style). Don't invent major lore — new
  gods, factions, story turns — without asking.

## 7. Balance and progression

The progression spine is the Adventurer rank **F → E → D → C → B → A** (`data/AdventurerRank`), with item
levels **F15 … A90** and +50 beyond A (`reforge/ItemLevel`).

- Everything new (item, mob, boss, reward, recipe, shop price) belongs to a rank and must not exceed what
  that rank gives. No early reward may skip ranks or hand out high-rank gear.
- **Ask before changing numbers of existing content** (damage, health, costs, XP, drop rates, cooldowns).
- For every new number, say in your summary which rank it targets and why you chose it, so the maintainers
  can review it. `commands/BalanceReport` helps compare.
- Prefer config values (`RpgServerConfig`) for tunables that players may want to adjust.

## 8. Definition of done

A task is done when:

1. It **compiles** (`./gradlew build`), or, if the build couldn't run, the IDE shows no errors and you say
   the build is pending.
2. **Lang is complete**: every new key exists in `es_es` and `en_us`.
3. No file outside your task's file list was touched.
4. You end with a **short summary in Spanish** for the maintainers:
   - files created / modified;
   - new numbers and their rank justification (section 7);
   - anything the other agent or a maintainer must do (missing methods, merges);
   - **what to test in-game** to verify it.
5. If the change touches **story or lore**, say so explicitly so the lore bible gets updated. The lore
   bible is a document the maintainers keep **outside this repo**. Don't look for it or create one in the
   repo: put a "Lore:" line in your summary with what changed.
6. **`MEMORY.md` is updated** (in Spanish):
   - "Estado actual": what now exists and whether it was built / playtested;
   - "Decisiones": any new maintainer decision, with its reason;
   - "Aprendizajes": bugs or traps worth remembering;
   - "Próximos pasos": tick off what you finished and add what is left.

   Keep it to ~50 lines: merge or delete old entries instead of only appending. Never put real names or
   personal details in it (nicknames only). If another agent is working in parallel, only the agent that
   commits last edits it, to avoid conflicts; the other one puts its notes in its summary.

## 9. Talking to the maintainers

- Answer in **Spanish**.
- Be honest about what was verified: "compila" is not "probado en el juego". Nothing is playtested until
  a maintainer says so.
- Ask when a decision is theirs (design, lore, balance, what to delete). Don't ask about things you can
  check in the code yourself.
