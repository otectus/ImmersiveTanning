# Commands

Immersive Tanning registers one command root, `/immersive_tanning`, on both **Forge 1.20.1** and **NeoForge 1.21.1**. Every subcommand requires **operator permission level 2** (cheats enabled in single player).

## Command reference

| Command | Arguments | Effect |
|---|---|---|
| `/immersive_tanning report` | — | Prints active explicit and auto-detected bench recipes, suppressed crafting recipes, recipes converted to Binding Leather, hide sources and covered entity types, hide traits, hide-mounting recipes, missing/invalid hide sources, loaded or skipped work patterns, Genetic Animals hook/mode status, and up to 20 recipe detection/replacement notes. |
| `/immersive_tanning inspect <entity>` | `<entity>` (single entity selector, e.g. `@e[type=cow,sort=nearest,limit=1]`) | Explains how that live entity's hide drops are decided (adult/juvenile state, winning hide source and priority, shadowed sources, drop stage, carcass rules, and Genetic Animals mode/hooks). Never rolls a drop. |
| `/immersive_tanning inspect type <entity type>` | `<entity type>` (summonable entity resource ID, e.g. `eanimod:enhanced_cow`) | Explains how an entity type's hide drops are decided without needing a live instance in the world. |
| `/immersive_tanning advance <pos> <ticks>` | `<pos>` (loaded block position), `<ticks>` (`1`–`1000000`) | Moves the world-time steeping or drying clock forward by `<ticks>` on a **Tanner's Vat** or **Tanner's Rack** at `<pos>` (for testing; paused vat hides without water are not advanced). |

## Diagnostic workflows

- **Check datapack and recipe routing health:** Run `/immersive_tanning report` after `/reload` or modpack changes. Any malformed `hide_sources` or `work_patterns` JSON files, ignored `replaces` targets, or missing Genetic Animals hooks appear directly in its output.
- **Debug why a mob dropped (or didn't drop) a hide:** Look at the mob and run `/immersive_tanning inspect @e[sort=nearest,limit=1]` (or `/immersive_tanning inspect type <modid>:<entity>`). It shows which `hide_sources` file won by priority, which tags matched, any lower-priority files shadowed by it, and whether Butchery carcass rules or Genetic Animals `NATIVE`/`TANNING` rules apply.
- **Test vat or rack timing quickly:** Stand beside a vat or rack, point at it to tab-complete its coordinates, and run `/immersive_tanning advance <x> <y> <z> 3600`.
