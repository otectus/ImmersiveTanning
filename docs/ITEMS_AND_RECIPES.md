# Items and recipes

Immersive Tanning adds **3 workstations**, **14 non-block items** (**17 registered item IDs total** including the 3 workstation blocks, loop-registered hide sizes, and leather finishes), crafting-table recipes, and bench leatherworking recipes.

## Blocks and items

| Item / Block | ID | Stack | Notes |
|---|---|---:|---|
| **Tanner's Rack** | `immersive_tanning:tanners_rack` | 64 | Station for fleshing raw hides and finishing/drying wet tanned hides |
| **Tanner's Vat** | `immersive_tanning:tanners_vat` | 64 | Station for steeping scraped hides in water and bark (redstone comparator output) |
| **Leatherworker's Bench** | `immersive_tanning:leatherworkers_bench` | 64 | Station for pattern selection, cutting, panel assembly, stitching, and patching |
| **Tanner's Knife** | `immersive_tanning:tanners_knife` | 1 | `250` durability (repaired with `#forge:ingots/iron` / `#c:ingots/iron`). Strips bark from logs, fleshes hides, cuts leather panels |
| **Awl** | `immersive_tanning:awl` | 1 | `200` durability (repaired with `#forge:nuggets/iron` / `#c:nuggets/iron`). Stitches at the bench; patches worn leather in the field with scraps |
| **Small / Medium / Large Hide** | `immersive_tanning:small_hide`, `medium_hide`, `large_hide` | 16 | Raw animal hides yielding `1`, `2`, or `3` leather. Carry optional innate traits |
| **Scraped Hide** | `immersive_tanning:scraped_hide` | 16 | Fleshed hide storing size, rounded Integrity (`0–100` by 10s), and trait |
| **Wet Tanned Hide** | `immersive_tanning:wet_tanned_hide` | 16 | Steeped hide ready to lace into a Tanner's Rack (also stores paused drying state if unhooked early) |
| **Supple / Harness / Hardened Leather** | `immersive_tanning:supple_leather`, `harness_leather`, `hardened_leather` | 64 | Finished leathers used at the Leatherworker's Bench or cut into Binding Leather |
| **Binding Leather** | `immersive_tanning:binding_leather` | 64 | Replaces vanilla `minecraft:leather` in recipes, loot, and trades |
| **Leather Scraps** | `immersive_tanning:leather_scraps` | 64 | Offcuts from the bench and cut Binding Leather; patches damaged leatherwork with an Awl |
| **Bark** | `immersive_tanning:bark` | 64 | Stripped from logs with a Tanner's Knife; provides 1 tannin charge per bark in the vat |
| **Unfinished Leatherwork** | `immersive_tanning:unfinished_leatherwork` | 1 | Holds a bench job picked up after the first cut; place on any bench to resume *(not in creative tab)* |

## Crafting table recipes

### Workstations

**Tanner's Rack** (`7 Sticks + 1 String`)
```text
[ Stick ] [ Stick ] [ Stick ]
[ Stick ] [ String] [ Stick ]
[ Stick ] [       ] [ Stick ]
```

**Tanner's Vat** (`5 Planks + 2 Iron Ingots`)
```text
[ Planks] [       ] [ Planks]
[ Iron  ] [       ] [ Iron  ]
[ Planks] [ Planks] [ Planks]
```

**Leatherworker's Bench** (`4 Planks + 1 String + 1 Iron Ingot`)
```text
[ String] [ Iron  ] [       ]
[ Planks] [ Planks] [       ]
[ Planks] [ Planks] [       ]
```

### Tools

**Tanner's Knife** (`1 Iron Ingot` or `1 Flint` + `1 Stick`)
```text
[       ] [ Iron Ingot / Flint ]
[ Stick ] [                    ]
```

**Awl** (`1 Iron Nugget` or `1 Bone` + `1 Stick`)
```text
[       ] [ Iron Nugget / Bone ]
[ Stick ] [                    ]
```

### Leather conversion and scraps

- **Binding Leather** *(shapeless)*: Any `1` finished leather (`#immersive_tanning:finished_leather`: Supple, Harness, or Hardened) → `1` **Binding Leather**.
- **Vanilla Leather conversion** *(shapeless)*: `1` leftover `minecraft:leather` → `1` **Binding Leather**.
- **Leather Scraps** *(shapeless)*: `1` **Binding Leather** → `3` **Leather Scraps**.

## How Binding Leather replaces vanilla leather

To keep books, item frames, modded crafting recipes, loot tables, and villager trades working smoothly alongside the tannery system without letting raw vanilla leather bypass it:

- **Recipe ingredients (`IngredientMixin`):** Any recipe ingredient referencing `minecraft:leather` resolves to **Binding Leather** instead (affecting books, item frames, anvil repairs on leather armor, and modded recipes).
- **Recipe outputs (`TanningData`):** Any crafting, smelting, blasting, smoking, campfire cooking, or stonecutting recipe that outputs `minecraft:leather` (such as crafting 4 Rabbit Hides) outputs **Binding Leather** instead.
- **Loot & mob drops:** Vanilla leather generated in chest loot, fishing, or mob drops is swapped to **Binding Leather** when `bindingLeather.replaceLeatherLoot = true`.
- **Villager & wandering trader offers:** Offers buying or selling vanilla leather use **Binding Leather** when `bindingLeather.replaceLeatherInTrades = true`.
- **Tags:** Only `immersive_tanning:binding_leather` is in `#forge:leather` (Forge 1.20.1) and `#c:leathers` (NeoForge 1.21.1). Finished leathers (`Supple`, `Harness`, `Hardened`) are **not** in those common leather tags, so you cut them 1:1 into Binding Leather when needed for non-equipment recipes.

## Leatherworker's Bench recipes

Vanilla leather armor, leather horse armor, and the saddle are made exclusively at the **Leatherworker's Bench** (their crafting-table recipes are disabled while `replaceLeatherEquipmentRecipes = true`).

| Output | Leather | Auxiliaries | Work pattern |
|---|---:|---|---|
| **Leather Helmet** | 5 | — | `helmet` (4 cuts, 4 panels, 11 stitches) |
| **Leather Chestplate** | 8 | — | `chestplate` (4 cuts, 4 panels, 12 stitches) |
| **Leather Leggings** | 7 | — | `leggings` (3 cuts, 3 panels, 14 stitches) |
| **Leather Boots** | 4 | — | `boots` (6 cuts, 6 panels, 12 stitches) |
| **Leather Horse Armor** | 7 | — | `horse_armor` (4 cuts, 4 panels, 13 stitches) |
| **Saddle** | 5 | `1 Iron Ingot` (`#forge:ingots/iron` / `#c:ingots/iron`), `2 String` | `saddle` (4 cuts, 5 panels including iron hardware, 14 stitches) |

### Automatic equipment detection

When `recipes.autoDetectLeatherEquipment = true`, Immersive Tanning scans crafting recipes at world load and `/reload` and converts qualifying recipes into bench recipes automatically:

- The result must be **unstackable** (`maxStackSize == 1`), not excluded (`#immersive_tanning:non_leatherwork_equipment`, `recipeBlacklist`, or `modBlacklist`), and either leather armor (`ArmorMaterials.LEATHER`, `DyeableLeatherItem` on 1.20.1, or `#minecraft:dyeable` on 1.21.1) or tagged in `#immersive_tanning:leatherwork_equipment`.
- At least one ingredient must accept only leather (`#immersive_tanning:leather_ingredients`), and no ingredient may itself be damageable equipment (so armor upgrades stay at crafting/smithing tables).
- Stackable items (books, item frames, Lycanites saddles) always remain normal crafting recipes.

## Villager trades and MCA tanneries

When `progression.enableVillagerTrades = true`:

- **Leatherworker villagers** keep their vanilla offers (with leather armor and saddles upgraded to **village-quality leatherwork** signed with the villager's name) plus:
  - **Level 1:** Sells `Tanner's Knife` (3 emeralds), sells `Awl` (2 emeralds), buys `3 Medium Hides` (1 emerald).
  - **Level 2:** Sells `12 Bark` (1 emerald), buys `2 Large Hides` (1 emerald).
  - **Level 3:** Sells village-made `Supple Leather Boots` (~5 emeralds) and `Harness Leather Leggings` (~7 emeralds).
  - **Level 4:** Sells village-made `Hardened Leather Chestplate` (~10 emeralds) and `Harness Saddle` (~8 emeralds).
  - **Level 5:** Sells village-made `Insulating Supple Leather Boots` (~16 emeralds) and `Heatproof Hardened Leather Helmet` (~16 emeralds).
- **More Villagers — Hunter:** Buys `3 Medium Hides` (Lv 1), sells `Tanner's Knife` (Lv 2), buys `2 Large Hides` (Lv 3), sells a random **Large Trophy Hide** with an innate trait (Lv 4, 12 emeralds).
- **Wandering Trader:** Rare trade pool includes a random **Large Trophy Hide** (10 emeralds).
- **MCA Reborn:** A building containing **2 Tanner's Racks** and **1 Tanner's Vat** registers as a **Tannery** (`mca:building_types/compat/immersive_tanning/tannery`).

## JEI integration and advancements

### JEI categories

1. **Tannery:** Shows each hide size (along with compatible mountable pelts/skins from other mods), Tanner's Rack + Tanner's Knife -> Scraped Hide -> Tanner's Vat (water + `#immersive_tanning:tannin_sources`) -> Wet Tanned Hide -> Tanner's Rack -> Supple / Harness / Hardened Leather.
2. **Leatherworking:** Shows finished leather of any finish, auxiliaries, bench catalyst, cut/panel/stitch counts, and whether the recipe is explicit or auto-detected. While focused at an idle bench, clicking **Prepare at bench** prepares the recipe directly.
3. **Item info pages:** Added for all 3 stations, both tools, Bark, Leather Scraps, Binding Leather, Raw Hides, all 3 Finished Leathers, and (when Genetic Animals is loaded) Genetic Animals hides, Binding Leather, and tack.

### Advancements

All 9 advancements live under the **Immersive Tanning** tab:

| Advancement | Parent | Type | Requirement |
|---|---|---|---|
| **Immersive Tanning** | *(root)* | Task | Pick up any raw hide (`#immersive_tanning:raw_hides`) |
| **Bark and Bite** | Root | Task | Strip bark from a log with a Tanner's Knife |
| **Scraping By** | Root | Task | Finish fleshing a hide on a Tanner's Rack |
| **Steeped** | Scraping By | Task | Lift a tanned hide out of a Tanner's Vat |
| **A Fine Finish** | Steeped | Task | Collect finished leather from a Tanner's Rack |
| **A Stitch in Time** | A Fine Finish | Task | Tie off a finished piece at a Leatherworker's Bench |
| **Master Tanner** | A Stitch in Time | Challenge | Stitch a piece whose overall score reaches Masterwork (`90–100`) |
| **Patched Up** | A Stitch in Time | Task | Patch worn leather with Leather Scraps and an Awl (field or bench) |
| **Trophy Hide** | A Stitch in Time | Goal | Stitch a piece from leather carrying an innate hide trait |
