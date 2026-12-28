# Pack authors and API

All built-in data lives under `data/immersive_tanning/...` — using `pack_format: 15` on **Forge 1.20.1** and `pack_format: 34` (`neoforge:data_pack_format: 48`) on **NeoForge 1.21.1**. Datapacks placed in `<world>/datapacks/<pack>` override files at matching resource paths and merge tags normally; custom reloadable definitions live under any `<namespace>`.

> [!IMPORTANT]
> **1.20.1 vs 1.21.1 folder names:** Custom Immersive Tanning directories (`immersive_tanning/hide_sources/`, `hide_traits/`, `work_patterns/`, `seam_patterns/`) keep the **exact same plural folder names** on both platforms. Vanilla Minecraft datapack folders are **plural** on 1.20.1 (`recipes/`, `loot_tables/`, `advancements/`, `tags/blocks/`, `tags/items/`, `tags/entity_types/`) and **singular** on 1.21.1 (`recipe/`, `loot_table/`, `advancement/`, `tags/block/`, `tags/item/`, `tags/entity_type/`).

## Datapack directory overview

| System | Forge 1.20.1 (`data/<ns>/...`) | NeoForge 1.21.1 (`data/<ns>/...`) | Merge / override | Reloaded by |
|---|---|---|---|---|
| **Hide sources** | `immersive_tanning/hide_sources/<name>.json` | `immersive_tanning/hide_sources/<name>.json` | Highest `priority` wins (ties by reverse ID) | `/reload` |
| **Hide traits** | `immersive_tanning/hide_traits/<name>.json` | `immersive_tanning/hide_traits/<name>.json` | Same path replaces; new IDs add | `/reload` |
| **Hide mounting** | `recipes/<path>.json` (`hide_mounting`) | `recipe/<path>.json` (`hide_mounting`) | Standard recipe override + loader conditions | `/reload` |
| **Bench recipes** | `recipes/<path>.json` (`leatherworking`) | `recipe/<path>.json` (`leatherworking`) | Standard recipe override + loader conditions | `/reload` |
| **Work patterns (v1)** | `immersive_tanning/work_patterns/<name>.json` | `immersive_tanning/work_patterns/<name>.json` | Same ID replaces; new IDs add | `/reload` |
| **Legacy seam patterns** | `immersive_tanning/seam_patterns/<name>.json` | `immersive_tanning/seam_patterns/<name>.json` | Same ID replaces (adapted if no work pattern matches) | `/reload` |
| **Tags** | `tags/{blocks,items,entity_types,damage_type}/...` | `tags/{block,item,entity_type,damage_type}/...` | Standard tag merge (`"replace": true` clears) | `/reload` |
| **Loot functions** | Inside `loot_tables/*.json` | Inside `loot_table/*.json` | Standard loot table override | `/reload` |

Run `/immersive_tanning report` after `/reload` to check for skipped invalid JSON files, missing entity IDs, or recipe replacement notes.

---

## Hide sources

Path: `data/<namespace>/immersive_tanning/hide_sources/<name>.json`

Controls which mobs drop hides, how many, what size, and what innate trait (if any) they carry.

- **`entities`**: Array of entity IDs and/or `#namespace:entity_tag` references.
- **`size`**: `"small"`, `"medium"`, `"large"`, or `"none"` (explicit suppression).
- **`count`**: Integer `0–64` (default `1`). Setting `"size": "none"` or `"count": 0` explicitly stops an entity from dropping hides (leaving its vanilla drops untouched, unlike having no matching source).
- **`trait`**: *(Optional)* Hide trait ID (`immersive_tanning:heatproof`, etc.).
- **`priority`**: Integer (default `0`). When multiple sources match an entity, the highest `priority` wins (ties break deterministically by ID).
- Invalid files are skipped with an error logged and reported in `/immersive_tanning report`.

### Examples: custom creature hide and suppressing a mob

```json
{
  "entities": [
    "minecraft:hoglin",
    "#forge:boars"
  ],
  "size": "large",
  "count": 1,
  "trait": "immersive_tanning:tough",
  "priority": 10
}
```

To explicitly exempt an animal from dropping hides at high priority:

```json
{
  "entities": [
    "minecraft:pig"
  ],
  "size": "none",
  "priority": 50
}
```

---

## Hide traits

Path: `data/<namespace>/immersive_tanning/hide_traits/<name>.json`

The resource location `<namespace>:<name>` becomes the trait ID, and its display name reads the language key `hide_trait.<namespace>.<name>`.

- **`effect`**: Registered trait effect ID. Built-in effects:
  - `immersive_tanning:heatproof` (`-12.5% × strength` damage from `#immersive_tanning:resisted_by/heatproof`)
  - `immersive_tanning:insulating` (`-25% × strength` damage from `#immersive_tanning:resisted_by/insulating`)
  - `immersive_tanning:lightweight` (`+1.5% × strength` movement speed)
  - `immersive_tanning:tough` (`+25% × strength` durability)
  - `immersive_tanning:water_resistant` (`+5% × strength` swim speed, `-15% × strength` damage from `#immersive_tanning:resisted_by/water_resistant`)
- **`strength`**: Float in `(0, 10]` (default `1.0`). Built-in `ironhide` and `tidehide` use `1.6`.
- **`color`**: Hex `#RRGGBB` (default `"#C8A060"`).

```json
{
  "effect": "immersive_tanning:heatproof",
  "strength": 1.25,
  "color": "#E0703A"
}
```

---

## Hide mounting recipes

- **Forge 1.20.1 path:** `data/<namespace>/recipes/<name>.json` (uses `"conditions"` + `"forge:mod_loaded"`)
- **NeoForge 1.21.1 path:** `data/<namespace>/recipe/<name>.json` (uses `"neoforge:conditions"` + `"neoforge:mod_loaded"`)

Lets another mod's skin, pelt, or fur mount onto the Tanner's Rack as a raw hide of a given size and optional trait. Because this is a `Recipe`, it syncs to clients for JEI/tooltips and honors loader conditions.

**Forge 1.20.1:**
```json
{
  "type": "immersive_tanning:hide_mounting",
  "conditions": [
    { "type": "forge:mod_loaded", "modid": "butchery" }
  ],
  "ingredient": [
    { "item": "butchery:polar_bear_skin" }
  ],
  "size": "large",
  "trait": "immersive_tanning:insulating"
}
```

**NeoForge 1.21.1:**
```json
{
  "type": "immersive_tanning:hide_mounting",
  "neoforge:conditions": [
    { "type": "neoforge:mod_loaded", "modid": "butchery" }
  ],
  "ingredient": [
    { "item": "butchery:polar_bear_skin" }
  ],
  "size": "large",
  "trait": "immersive_tanning:insulating"
}
```

---

## Leatherworking bench recipes

- **Forge 1.20.1 path:** `data/<namespace>/recipes/<name>.json` (`"result": { "item": "..." }`)
- **NeoForge 1.21.1 path:** `data/<namespace>/recipe/<name>.json` (`"result": { "id": "..." }`, parsed via `ItemStack.STRICT_CODEC`)

Defines an explicit Leatherworker's Bench craft.

- **`leather`**: Integer `1–64` (all units must share one finish and trait).
- **`auxiliary`**: *(Optional)* Array of `{"ingredient": ..., "count": N}`.
- **`result`**: Output `ItemStack` (`{"item": "<id>"}` on Forge 1.20.1; `{"id": "<id>"}` on NeoForge 1.21.1).
- **`seam`**: *(Optional)* Seam ID; inferred from armor slot, item tag `<ns>:seams/<path>`, or item name if omitted.
- **`work_pattern`**: *(Optional)* Work pattern ID (`immersive_tanning:saddle`, etc.). Resolution order:
  1. Explicit `work_pattern`
  2. `work_patterns` matching the resolved `seam` ID
  3. Adapted legacy `seam_patterns` matching `seam` ID
  4. `immersive_tanning:generic_wrap` fallback
- **`replaces`**: *(Optional)* Single recipe ID or array of crafting recipe IDs to disable while `replaceLeatherEquipmentRecipes = true`, this recipe is active/makeable (all auxiliaries match real items), the target recipe is a crafting recipe producing the same item, and neither `recipeBlacklist` nor `modBlacklist` blocks it. Without `replaces`, only crafting recipes of the same item that contain leather are suppressed.

**Forge 1.20.1:**
```json
{
  "type": "immersive_tanning:leatherworking",
  "conditions": [
    { "type": "forge:mod_loaded", "modid": "iceandfire" },
    { "type": "forge:item_exists", "item": "iceandfire:armor_red_chestplate" }
  ],
  "leather": 2,
  "auxiliary": [
    {
      "ingredient": { "item": "iceandfire:dragonscales_red" },
      "count": 8
    }
  ],
  "result": { "item": "iceandfire:armor_red_chestplate" },
  "seam": "immersive_tanning:chestplate",
  "replaces": [
    "iceandfire:armor_red_chestplate"
  ]
}
```

**NeoForge 1.21.1:**
```json
{
  "type": "immersive_tanning:leatherworking",
  "neoforge:conditions": [
    { "type": "neoforge:mod_loaded", "modid": "iceandfire" },
    { "type": "neoforge:item_exists", "item": "iceandfire:armor_red_chestplate" }
  ],
  "leather": 2,
  "auxiliary": [
    {
      "ingredient": { "item": "iceandfire:dragonscales_red" },
      "count": 8
    }
  ],
  "result": { "id": "iceandfire:armor_red_chestplate" },
  "seam": "immersive_tanning:chestplate",
  "replaces": [
    "iceandfire:armor_red_chestplate"
  ]
}
```

---

## Work patterns (`schema_version: 1`)

Path: `data/<namespace>/immersive_tanning/work_patterns/<name>.json`

Defines panel outlines, cuts, assembly targets, dependencies, and stitch joins for the bench. Coordinates use normalized `0..1` units with `x` right and `y` down (panel-local space for outlines/cuts/join paths; work-plane space for `layout` and `assembly.target`).

Validation limits:
- **`panels`** (`1–8`): `id` (unique), `outline` (`3–32` `[x, y]` points), `size` (`[w, h]` in `0.08–0.95`), optional `layout` (`[x, y]` in `0–1`), `layout_rotation_deg` (`-360..360`), `kind` (`"leather"` default or `"hardware"`), `group` (translation suffix under `work.immersive_tanning.group.<group>`), and `depends_on` (array of panel IDs that must be seated first, acyclic).
- **`cuts`** (`0–8`): `id`, `panel` (cannot be `"hardware"`), `path` (`2–32` points, arc length `>= 0.05`), `tolerance` (`0.01–0.25`, default `0.06`).
- **`assembly`**: Per panel: `panel`, optional `anchor`, `target` (`[x, y]`), `rotation_deg`, `position_tolerance` (`0.02–0.3`, default `0.08`), `rotation_tolerance_deg` (`2–90`, default `15`).
- **`joins`** (`1–8`, total `actions` across all joins `<= 20`): `id`, `a` and `b` (`{"panel": "...", "path": [[x,y], ...]}` with length `>= 0.04`), `actions` (`1–12` stitches, default `4`), `pull` (`0.02 < min < ideal < max <= 0.8`), optional `kind` (`"seam"` | `"fold"` | `"hardware"`), optional `group`.
- **`quality_weights`**: `cutting`, `assembly`, `stitching` in `0..1` (sum `> 0`; defaults `0.25 / 0.15 / 0.6`).
- **`presentation`**: Optional presentation ID (e.g. `"immersive_tanning:saddle_tree"`).

```json
{
  "schema_version": 1,
  "panels": [
    {
      "id": "strap",
      "group": "strap",
      "outline": [[0.04, 0.20], [0.96, 0.20], [0.96, 0.80], [0.04, 0.80]],
      "size": [0.58, 0.14],
      "layout": [0.46, 0.42],
      "layout_rotation_deg": 0
    },
    {
      "id": "keeper",
      "group": "strap",
      "depends_on": ["strap"],
      "outline": [[0.10, 0.15], [0.90, 0.15], [0.90, 0.85], [0.10, 0.85]],
      "size": [0.16, 0.18],
      "layout": [0.50, 0.72],
      "layout_rotation_deg": 0
    }
  ],
  "cuts": [
    {
      "id": "strap_cut",
      "panel": "strap",
      "path": [[0.04, 0.20], [0.96, 0.20], [0.96, 0.80], [0.04, 0.80], [0.04, 0.20]],
      "tolerance": 0.05
    },
    {
      "id": "keeper_cut",
      "panel": "keeper",
      "path": [[0.10, 0.15], [0.90, 0.15], [0.90, 0.85], [0.10, 0.85], [0.10, 0.15]],
      "tolerance": 0.05
    }
  ],
  "assembly": [
    {
      "panel": "strap",
      "anchor": "jig",
      "target": [0.46, 0.52],
      "rotation_deg": 0,
      "position_tolerance": 0.07,
      "rotation_tolerance_deg": 18
    },
    {
      "panel": "keeper",
      "anchor": "jig",
      "target": [0.70, 0.52],
      "rotation_deg": 0,
      "position_tolerance": 0.07,
      "rotation_tolerance_deg": 18
    }
  ],
  "joins": [
    {
      "id": "keeper_loop",
      "group": "strap",
      "kind": "seam",
      "a": { "panel": "strap", "path": [[0.65, 0.28], [0.88, 0.28]] },
      "b": { "panel": "keeper", "path": [[0.20, 0.22], [0.80, 0.22]] },
      "actions": 4,
      "pull": { "min": 0.16, "ideal": 0.22, "max": 0.30 }
    }
  ],
  "quality_weights": { "cutting": 0.3, "assembly": 0.2, "stitching": 0.5 }
}
```

### Legacy seam patterns (1.2 compatibility)

Path: `data/<namespace>/immersive_tanning/seam_patterns/<name>.json`

Legacy 1.2 seam files (`panels`, `seams` with `stitches`, plus ignored rhythm timing fields `rhythm`, `beat_ms`, `window_ms`, `perfect_ms`, `lead_ms`) still load and are automatically converted by `WorkPattern.fromLegacy` when no `work_pattern` with that ID exists:

```json
{
  "panels": [[[0.2, 0.2], [0.8, 0.2], [0.8, 0.8], [0.2, 0.8]]],
  "seams": [{ "path": [[0.25, 0.3], [0.75, 0.3]], "stitches": 6 }],
  "rhythm": [1, 0.75],
  "beat_ms": 520,
  "window_ms": 170,
  "perfect_ms": 45,
  "lead_ms": 900
}
```

---

## Loot functions

- **`immersive_tanning:set_hide_trait`:** Adds an innate trait to a raw hide, processed hide, finished leather, or finished gear piece (e.g., for dungeon chests or quest rewards).
  ```json
  {
    "function": "immersive_tanning:set_hide_trait",
    "trait": "immersive_tanning:insulating"
  }
  ```
- **`immersive_tanning:set_leatherwork`:** Turns an item into finished leatherwork from a non-player craftsman. `finish`, `integrity`, `workmanship` (exact integer or any vanilla `NumberProvider`), and `trait` are all optional (defaults to random finish and village quality spread).
  ```json
  {
    "function": "immersive_tanning:set_leatherwork",
    "finish": "harness",
    "integrity": { "type": "minecraft:uniform", "min": 65, "max": 95 },
    "workmanship": 80,
    "trait": "immersive_tanning:tough"
  }
  ```

---

## Tags reference

| Type | Tag | Purpose |
|---|---|---|
| Block | `immersive_tanning:bark_sources` | Blocks strippable with the Tanner's Knife (default `#minecraft:logs`) |
| Entity | `immersive_tanning:carcass_animals` | Adult animals whose hides are suppressed on carcass kills |
| Damage | `immersive_tanning:resisted_by/heatproof` | Damage types reduced by Heatproof |
| Damage | `immersive_tanning:resisted_by/insulating` | Damage types reduced by Insulating |
| Damage | `immersive_tanning:resisted_by/water_resistant` | Damage types reduced by Water-Resistant |
| Item | `immersive_tanning:raw_hides` | `small_hide`, `medium_hide`, `large_hide` |
| Item | `immersive_tanning:finished_leather` | `supple_leather`, `harness_leather`, `hardened_leather` |
| Item | `immersive_tanning:tannin_sources` | Vat tannin items (`bark`, `#forge:bark`, `#c:bark`, `farmersdelight:tree_bark`) |
| Item | `immersive_tanning:leather_ingredients` | Items recognized as leather during recipe detection (`minecraft:leather`, `binding_leather`, `#forge:leather` / `#c:leathers`, `#immersive_tanning:finished_leather`) |
| Item | `immersive_tanning:leatherwork_equipment` | Unstackable items whose leather crafting recipes auto-route to the bench |
| Item | `immersive_tanning:non_leatherwork_equipment` | Items excluded from both explicit and auto-detected bench recipes |
| Item | `immersive_tanning:replaced_by_hides` | Mob drops removed when an animal drops a hide (`minecraft:leather`, `minecraft:rabbit_hide`) |
| Item | `immersive_tanning:field_repairable` | Damageable items scraps can repair even without bench NBT (vanilla leather armor) |
| Item | `immersive_tanning:scale_backed` | Armor using the lighter `scaleBacked` policy and no scrap repair by default |
| Item | `immersive_tanning:carcass_tools` | Weapons triggering carcass kills (`#forge:cleaver`, `#c:cleaver`) |
| Item | `immersive_tanning:carcasses` | Spawned carcass items checked on Genetic Animals deaths (`butchery:*_carcass`) |
| Item | `<namespace>:seams/<path>` | Assigns seam/work pattern `<namespace>:<path>` to tagged outputs lacking an explicit seam (e.g. `immersive_tanning:seams/saddle`, `immersive_tanning:seams/strap`) |
| Item | `forge:leather` (1.20.1), `c:leathers` (1.21.1) | Includes `immersive_tanning:binding_leather` |
| Item | `forge:skinning_knives` (1.20.1), `c:skinning_knives` | Includes `immersive_tanning:tanners_knife` |

Example item tag override (`data/my_pack/tags/items/leatherwork_equipment.json` on 1.20.1, or `data/my_pack/tags/item/leatherwork_equipment.json` on 1.21.1):

```json
{
  "replace": false,
  "values": [
    { "id": "mymod:leather_satchel", "required": false }
  ]
}
```

---

## Item NBT vs Data Components

- **Forge 1.20.1:** All item metadata lives inside a single root NBT compound `immersive_tanning` on the `ItemStack`.
- **NeoForge 1.21.1:** All item metadata uses strongly typed registered `DataComponentType`s (`ModDataComponents`) under `immersive_tanning:*`:
  - `immersive_tanning:hide_data` — Size, rounded Integrity, and innate trait on traited raw hides and processed hides (`scraped_hide`, `wet_tanned_hide`).
  - `immersive_tanning:leather_data` — Integrity and innate trait on finished leathers.
  - `immersive_tanning:leatherwork_data` — Finish, Integrity, Workmanship, optional trait, and crafter display name on finished equipment.
  - `immersive_tanning:crafter_id` — `UUID` of the player who stitched the piece at a bench.
  - `immersive_tanning:leatherwork_profile` — Recorded effect profile (e.g., `"scale_backed"`).
  - `immersive_tanning:durability_carry` — Fractional durability damage remainder carried between hits.
  - `immersive_tanning:paused_drying`, `immersive_tanning:fleshing_work`, `immersive_tanning:unfinished_job` — Portable station work state when hides or workpieces are removed mid-task.

Always prefer `ImmersiveTanningAPI.leatherwork(stack)` and `ImmersiveTanningAPI.playerMade(stack)` (or the loot functions `set_hide_trait` / `set_leatherwork`) rather than constructing raw NBT/components directly.

---

## World upgrades and removal

- **Adding to an existing world:** Safe at any time. Any existing `minecraft:leather` you already stored converts `1:1` to Binding Leather in a crafting grid. Newly generated villager offers use Binding Leather and village leatherwork; saved pre-existing Genetic Animals merchant offers auto-convert lazily when opened.
- **Upgrading from 1.2.x to 1.3.0 / 1.4.1 (Forge 1.20.1):** Worlds migrate in place once per loaded station:
  - **Tanner's Rack (v1 → v2):** Empty racks and drying hides keep their state; mounted raw hides receive fresh fleshing work.
  - **Tanner's Vat (v2 → v3):** Water, tannin, and hide timers remain intact (dry vats pause started hides cleanly); each hide keeps its one paddle-tending credit; pre-1.3 vats face North.
  - **Leatherworker's Bench (v1 → v2):** Escrowed materials from interrupted 1.2 stitching sessions move to the bench's output pad once for collection.
- **Removing the mod:** Back up the world first. Removing the mod deletes Immersive Tanning blocks/items (`tanners_rack`, `tanners_vat`, `leatherworkers_bench`, hides, finished/binding leathers, tools). Vanilla leather armor, saddles, and modded items created at the bench remain ordinary vanilla/modded items (with harmless unused `immersive_tanning` NBT tags or data components that Minecraft ignores).

---

## Java API for mod developers

Public entry points live in `com.otectus.immersivetanning.api`:

- **`ImmersiveTanningAPI.registerTraitEffect(ResourceLocation id, TraitEffect effect)`** — Register a custom `TraitEffect` during mod construction or `FMLCommonSetupEvent`; datapacks can then reference `id` in `hide_traits`. `TraitEffect` provides `addModifiers` (`net.minecraftforge.event.ItemAttributeModifierEvent` on Forge 1.20.1; `net.neoforged.neoforge.event.ItemAttributeModifierEvent` on NeoForge 1.21.1), `damageMultiplier`, `durabilityMultiplier`, and `descriptionArgs`.
- **`ImmersiveTanningAPI.leatherwork(ItemStack stack)`** — Returns `Optional<LeatherworkData>` (`finish()`, `integrity()`, `workmanship()`, `trait()`, `crafter()`).
- **`ImmersiveTanningAPI.playerMade(ItemStack stack)`** — Returns `true` only if a player stitched the item at a bench (distinguishing player work from villager/loot gear).
- **`ImmersiveTanningAPI.registerRecipeGate(ILeatherworkRecipeGate)`** / **`unregisterRecipeGate(...)`** — Refuse bench recipes to a player with a `Component` reason (checked in Pattern Book, on Prepare, and on Tie-off).
- **`ImmersiveTanningAPI.registerAssistSource(ITanningAssistSource)`** / **`unregisterAssistSource(...)`** — Provide per-player fleshing time multipliers when `work.challengeTiming = true` (multiplied and clamped to `1.0..minigames.maxAssistTimeMultiplier`).
- **Gameplay Bus Events (`com.otectus.immersivetanning.api.event`, posted on `MinecraftForge.EVENT_BUS` on Forge 1.20.1 and `NeoForge.EVENT_BUS` on NeoForge 1.21.1; server-side, non-cancellable):**
  - `HideFleshedEvent`: Fired when fleshing completes before the `Scraped Hide` is created; `getScore()` / `setScore(int)` adjusts Integrity (`0–100`), and `isTimedOut()` indicates challenge timeout.
  - `LeatherworkStitchedEvent`: Fired on tie-off before `LeatherworkData` is applied; exposes mutable `getItem()`, `getRecipeId()`, `getFinish()`, `getIntegrity()`, `getTrait()`, `getLeatherUsed()`, `getBench()`, `isTimedOut()`, and `getWorkmanship()` / `setWorkmanship(int)` (which XP and `Master Tanner` follow).
