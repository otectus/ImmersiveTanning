# Compatibility

Immersive Tanning (**1.4.1**) has **no mandatory dependencies** beyond **Minecraft Forge 1.20.1 (`47.0+`, Java 17)** or **NeoForge 1.21.1 (`21.1.150+`, Java 21)**. Every third-party integration below activates automatically via datapacks, tags, recipe conditions, or safe optional mixins only when the corresponding mod is installed.

## Platform comparison (Forge 1.20.1 vs NeoForge 1.21.1)

Gameplay mechanics, workstations, structured 1.4 blueprints, finishes, traits, commands, and TOML configuration files are identical across both editions. Under-the-hood platform differences relevant to pack makers and server admins:

| Area | Forge 1.20.1 (`1.4.1`) | NeoForge 1.21.1 (`1.4.1`) |
|---|---|---|
| **Published JAR** | `immersive-tanning-1.4.1.jar` | `immersive-tanning-neoforge-1.21.1-1.4.1.jar` |
| **Loader & Java** | Forge `47.0+` (tested `47.4.23`), Java `17` | NeoForge `21.1.150+` (tested `21.1.268`), Java `21` |
| **Item state storage** | Root `immersive_tanning` NBT compound | Strongly typed `DataComponentType`s (`immersive_tanning:*` in `ModDataComponents`) |
| **Networking** | `SimpleChannel` protocol `"3"` | `CustomPacketPayload` + `StreamCodec` (`PayloadRegistrar` version `"3"`) |
| **Datapack folders & format** | `pack_format: 15`; plural (`recipes/`, `loot_tables/`, `advancements/`, `tags/items/`, `tags/blocks/`, `tags/entity_types/`) | `pack_format: 34` (`neoforge:data_pack_format: 48`); singular (`recipe/`, `loot_table/`, `advancement/`, `tags/item/`, `tags/block/`, `tags/entity_type/`) |
| **Recipe conditions & outputs** | `"conditions"` (`forge:mod_loaded`, `forge:item_exists`); `"result": {"item": "..."}` | `"neoforge:conditions"` (`neoforge:mod_loaded`, `neoforge:item_exists`); `"result": {"id": "..."}` |
| **Common convention tags** | `#forge:leather`, `#forge:ingots/iron`, `#forge:nuggets/iron`, `#forge:skinning_knives` + `#c:skinning_knives` | `#c:leathers`, `#c:ingots/iron`, `#c:nuggets/iron`, `#c:skinning_knives` (plus `#c:bark` & `#forge:bark` in `tannin_sources`) |
| **Optional JEI / Jade** | JEI `15.0+` (`15.20.0.135`), Jade `11.13` | JEI `19.0+` (`19.44.0.403`), Jade `15.0+` |
| **Vat automation & stripping** | `ForgeCapabilities` (`ITEM_HANDLER`, `FLUID_HANDLER`); `ToolActions.AXE_STRIP` | `Capabilities.ItemHandler.BLOCK` / `FluidHandler.BLOCK`; `ItemAbilities.AXE_STRIP` |

## Genetic Animals (`eanimod`)

Verified against **Genetic Animals `0.11.12`** for 1.20.1/Forge (`GeneticAnimals-0_11_12.jar`, SHA-1 `7809ea135dd2abbb18060d832032b590ce0d8294`). On other Genetic Animals versions, optional hooks are verified as classes load and `/immersive_tanning report` lists any hook that did not apply (leaving Genetic Animals' own behavior intact for that path).

### Animal hide mapping

Default `hide_sources/compat/eanimod/` sources sit at `priority: 5` (above generic `#forge:*` tags so Genetic Animals' plural tags do not override them, and below user datapacks at priority `6+`):

| Entity | Hide size | Native Genetic Animals skin behavior |
|---|---|---|
| `eanimod:enhanced_cow` | Large | `0–5` leather by size, genes, age, and roll; none while burning |
| `eanimod:enhanced_mooshroom`, `enhanced_moobloom` | Large | Same as `enhanced_cow` |
| `eanimod:enhanced_llama` | Large | `0–2` leather, or wool depending on coat genes; none while burning |
| `eanimod:enhanced_sheep` | Medium | `1` leather only from short-coated sheep (max coat length `< 5`) dropping no wool |
| `eanimod:enhanced_pig` | Medium | None (drops pork only) |
| `eanimod:enhanced_rabbit` | Small | Rabbit hide (`1 + Looting`) or white wool depending on coat/size/fire |
| `eanimod:enhanced_chicken`, `enhanced_turtle`, `enhanced_axolotl`, `enhanced_horse` | None | Excluded (`enhanced_horse` is incomplete/unspawnable in `0.11.12`) |

### `NATIVE` mode (default) vs `TANNING` mode

Genetic Animals generates loot in Java (`dropCustomDeathLoot` + `dropEquipment`) rather than entity loot tables. Immersive Tanning brackets `LivingEntity#dropAllDeathLoot` and `Mob` equipment drops (`DeathDrops`) to separate natural biological loot from carried/worn cargo, then resolves hides once per death in `LivingDropsEvent`:

- **`NATIVE` (default, `compat.geneticAnimals.hideMode = "NATIVE"`):**
  - Converts only the actual leather and rabbit hides the animal's natural death loot dropped.
  - Each vanilla leather becomes 1 finished-leather unit's worth of raw hides using the fewest hides up to the species cap (`Large = 3`, `Medium = 2`, `Small = 1`):
    - **Cow / Llama (`Large` max):** `1` → Small, `2` → Medium, `3` → Large, `4` → Large + Small, `5` → Large + Medium.
    - **Sheep (`Medium` max):** `1` → Small, `2` → Medium, `3` → Medium + Small, `4` → 2 Medium, `5` → 2 Medium + Small.
  - Each dropped rabbit hide becomes 1 Small Hide.
  - If the animal dropped no skin (e.g., wool sheep/llama, burning animal, pig), **no hide is added**—this reflects Genetic Animals' genetics, not a missing drop. Immersive Tanning adds no extra Looting bonus in `NATIVE` mode.
- **`TANNING` (`hideMode = "TANNING"`):**
  - Every **adult** (using Genetic Animals' own `isBaby()` / configured adult age) drops its species' configured hide (`large`/`medium`/`small`), including pigs, woolly sheep/llamas, and burning animals.
  - `hides.lootingAddsHides` applies normally; babies drop none.
- **Cargo protection (both modes):** Carried chest contents, saddles, bridles, collars, blankets, carried vanilla leather, and carried raw hides always drop untouched and never trigger or suppress hide conversion.
- **Disabling GA drops/tack (`compat.geneticAnimals.enabled = false`):** Bypasses all GA hide sources (even generic `#forge:pigs` tags) and GA equipment/tack hooks; only global `bindingLeather` rules still apply.

### Tack, equipment preservation, and trades

- **Collars & bridles at the bench:** When `compat.geneticAnimals.leatherTackAtBench = true`, `eanimod:collar_basic_leather` (1 leather) and `eanimod:bridle_basic_leather` (4 leather, 2 iron nuggets) are stitched on the bench's `strap` pattern (`seams/strap`). Basic/western/English saddles, cloth tack, and ringed/belled/decorated items keep their native trades.
- **Metadata preservation on equip:** Genetic Animals normally rebuilds bridles and saddles from item/color when equipped by hand. Optional mixins keep the exact 1-item stack used (retaining finish, Integrity, Workmanship, trait, crafter, dye, enchantments, and custom name) across equipping, swapping, saving, and death. *(Finish and quality are a provenance record on tack and give no animal stat buffs.)*
- **Direct merchant offers:** Genetic Animals injects villager/wandering-trader offers directly; optional mixins and container-open normalization (`PlayerContainerEvent.Open`) convert vanilla leather in GA offers (both newly created and older saved ones) to **Binding Leather** when `replaceLeatherInTrades = true`, preserving uses, prices, discounts, and random dyes.

## Butchery (`butchery`)

- **Carcass kills:** On adults in `#immersive_tanning:carcass_animals`, weapons in `#immersive_tanning:carcass_tools` (`#forge:cleaver`, `#c:cleaver`) or enchanted with `hides.carcassEnchantments` (default `butchery:butcherstouch`) suppress raw hide drops so Butchery's carcass supplies the skin instead.
- **Butchery with Genetic Animals:** Butchery `5.3.1` creates carcasses for `#forge:sheep` (such as GA sheep -> `butchery:sheep_carcass`), not GA's plural tags (`#forge:cows`, `#forge:pigs`, `#forge:rabbits`, `#forge:llamas`). For GA animals, Immersive Tanning only suppresses the hide when an actual carcass item (`#immersive_tanning:carcasses` at `tickCount == 0`) spawns at death—a cleaver alone never destroys the hide.
- **Skin mounting:** All Butchery skins and pelts (`cow_skin`, `red/brown_mooshroom_skin`, horse/donkey/mule/llama/camel/panda/sniffer/pig/sheep/goat/wolf/ocelot/fox skins as plain hides; `polar_bear_skin` & `snow_fox_skin` as *Insulating*; `hoglin_skin` & `zoglin_skin` as *Tough*; `dolphin_skin` as *Water-Resistant*; `bat_skin` as *Lightweight*) mount directly on a **Tanner's Rack** via `hide_mounting` recipes.
- **Tool tag:** `immersive_tanning:tanners_knife` is in `#forge:skinning_knives` and `#c:skinning_knives`.

## Ice and Fire (`iceandfire`)

Verified against **Ice and Fire `2.1.13-beta-5`** and **Ice and Fire: Community Edition `1.2.7`** (both for 1.20.1; covering both `..._amythest` and `..._amethyst` item spellings).

### Dragon-scale armor at the bench

All 12 dragon-scale colors × 4 armor slots (**48 armor pieces**) stitch at the **Leatherworker's Bench** using finished leather as a backing and Ice and Fire's own scale counts (`replaces` disables Ice and Fire's crafting-table recipes while active):

| Piece | Finished leather | Dragon scales (matching color) | Bench pattern |
|---|---:|---:|---|
| Helmet | 1 | 5 | `helmet` |
| Chestplate | 2 | 8 | `chestplate` |
| Leggings | 2 | 7 | `leggings` |
| Boots | 1 | 4 | `boots` |

### Scale-backed finishes & repair

Dragon scales provide the armor's primary defense, so items tagged `#immersive_tanning:scale_backed` use the lighter `scaleBacked` config policy (recorded onto the item's `Profile = "scale_backed"` tag when crafted):

| Stat | Scale-backed | Ordinary leather |
|---|---|---|
| **Workmanship** (armor & finish effects) | `0.95× – 1.05×` | `0.85× – 1.15×` |
| **Integrity** (durability) | `0.90× – 1.10×` | `0.80× – 1.20×` |
| **Supple** (per piece) | `+1%` speed, `-4%` detection; boots muffle sculk | `+2.5%` speed, `-8%` detection; boots muffle sculk |
| **Harness** | `1.2×` durability; no scrap repair by default | `1.5×` durability; `2×` field repair |
| **Hardened** (per piece) | `+0.5` flat armor, `+0.25` toughness | `+75%` base armor, `+0.5` toughness |

Innate **hide traits** apply in full on top (e.g., *Heatproof* or *Insulating* dragon-scale armor). By default (`scaleBacked.allowScrapRepair = false`), Leather Scraps cannot patch dragon-scale armor—repair it on an anvil with matching dragon scales.

To disable Ice and Fire bench recipes and restore crafting-table recipes, add `"iceandfire"` to `recipes.modBlacklist` (or individual item recipe IDs to `recipes.recipeBlacklist`).

### Other Ice and Fire hooks

- **Hippogryph (`iceandfire:hippogryph`):** Drops a Large Hide with **Lightweight**.
- **Breath damage:** `iceandfire:dragon_fire` is in `#immersive_tanning:resisted_by/heatproof`, and `iceandfire:dragon_ice` is in `#immersive_tanning:resisted_by/insulating`.

## Creature, livestock, equipment, and world mods

- **Livestock tags (`#forge:*`):** Built-in `hide_sources` include both singular and plural Forge convention tags (`#forge:cow` / `#forge:cows`, `#forge:horses`, `#forge:pig` / `#forge:pigs`, `#forge:sheep`, `#forge:goat`, `#forge:wolves`, `#forge:rabbit` / `#forge:rabbits`, `#forge:foxes`, `#forge:donkey`, `#forge:mule`, `#forge:llamas`, `#forge:camel`), automatically covering livestock overhauls.
- **Dragn's Livestock & Pets:** Explicit hide sources for `dragnlivestock:caribou` (Large, *Insulating*), `o_mooshroom` (Large), `farm_goat` (Medium); `light_saddle`, `heavy_saddle`, `rodeo_harness`, `wagon_harness` (`seams/saddle`), and `dragnpets:leather_dog_armor` route to the bench.
- **Alex's Mobs & Alex's Mobs Delight:**
  - *Ironhide* from `rhinoceros` (Large); *Tidehide* from `sea_bear` (Large); *Heatproof* from `straddler`, `dropbear`; *Insulating* from `bison`, `moose`, `tusklin`, `snow_leopard`, `froststalker`; *Lightweight* from `kangaroo`, `gazelle`, `jerboa`; *Tough* from `elephant`, `grizzly_bear`, `komodo_dragon`; *Water-Resistant* from `crocodile`, `seal`, `caiman`, `platypus`; plain hides from `tiger`, `maned_wolf`, `anteater`, `tasmanian_devil`, `raccoon`, `skunk`.
  - `alexsmobs:kangaroo_hide` (*Lightweight* Medium) and `alexsmobsdelight:seal_leather_brown`/`gray` (*Water-Resistant* Medium) mount on the rack.
  - `alexsmobs:falconry_glove` and `alexsmobs:falconry_hood` route to the bench.
- **Lycanites Mobs:** Mobs without loot tables are caught via `LivingDropsEvent` whenever they drop leather: *Ironhide* from `makaalpha` & `zoataur` (2 Large Hides); *Insulating* from `maug`; *Lightweight* from `epion` & `balayang`; *Tough* from `warg` & `jabberwock`; plain hides from `maka`, `barghest`, `feradon`, `brucha`, `chupacabra`. Stackable Lycanites saddles remain crafting-table recipes.
- **Other pelts & creatures:** `legendarycreatures:hound` (Medium hide), `netherexp:warphopper_fur` (Medium, *Heatproof*), `tameablebeasts:racoon_fur` (Small).
- **Backpacks, quivers & saddlery:** Optional entries in `#immersive_tanning:leatherwork_equipment` route `sophisticatedbackpacks:backpack`, `supplementaries:quiver`, `travelersbackpack:standard`, `quark:backpack`, `spartanweaponry:small_arrow_quiver`, and `spartanweaponry:small_bolt_quiver` to the bench automatically.
- **Magic & elemental damage tags:** `#immersive_tanning:resisted_by/heatproof` includes `#irons_spellbooks:fire_magic`, `irons_spellbooks:fire_field`, `attributeslib:fire_damage`, and `cataclysm:flame_strike`. `#immersive_tanning:resisted_by/insulating` includes `#irons_spellbooks:ice_magic` and `attributeslib:cold_damage`.
- **Farmer's Delight:** `Tanner's Knife` implements `ToolActions.AXE_STRIP` (Forge 1.20.1) / `ItemAbilities.AXE_STRIP` (NeoForge 1.21.1) so Farmer's Delight's cutting board accepts it for log-stripping recipes; `farmersdelight:tree_bark` is in `#immersive_tanning:tannin_sources`.
- **Villages & progression:** **More Villagers** (`morevillagers:hunter`) buys hides and sells Large Trophy Hides; **MCA Reborn** recognizes `2 Tanners' Racks + 1 Tanner's Vat` as a **Tannery**; skill mods listening to experience orbs or `LeatherworkStitchedEvent` (such as Runic Skills) integrate with bench completion.

## JEI, Jade, performance, and camera mods

- **JEI (`15.0+` on 1.20.1 / `19.0+` on 1.21.1):** Registers *Tannery* and *Leatherworking* categories, info pages, and **Prepare at bench** transfer while focused on a bench.
- **Jade (`11.13` on 1.20.1 / `15.0+` on 1.21.1):** Displays live rack fleshing %, finish preview/treatment, drying %, owner/operator, vat water (in mB) & per-hide wait reasons, and bench stage/output pad count. Automatically hides while working in station focus unless `focus.jadeInFocus = true`.
- **FastSuite & ModernFix:** `IngredientMixin` uses Mixin priority `1500` on `Ingredient#getItems` `RETURN` so it runs cleanly after FastSuite/ModernFix overwrites. *(Note: with ModernFix's `faster_ingredients` enabled, ingredients referencing only `#forge:leather` or `#c:leathers` test the tag directly—since Binding Leather is in that tag, Binding Leather works everywhere, though leftover vanilla leather may also pass single-tag recipes if another mod adds it there.)*
- **Oculus / Embeddium / Iris / Sodium / camera mods:** Station focus applies its camera pose at the end of `Camera#setup` (`CameraMixin`, priority `2100`) alongside `EventPriority.LOWEST` FOV/angle hooks, and monitors actual camera position each frame (`StationFocus.verifyCamera`). If another mod repeatedly overrides the camera pose, Immersive Tanning falls back to **Stationary** view for that session with a notice so work never breaks.

## Multiplayer and client/server rules

- **Network protocol `3`:** Both client and server must have Immersive Tanning installed (`1.3.0+` / `1.4.1`) on the same Minecraft and loader edition.
- **Server-authoritative stations:** Clients send bounded input intents only (`StationCommandPacket`); the server validates reach (`minigames.maxStationDistance`), line of sight, tool presence, rate limit (24/sec, burst 36), path budget, and ownership before replaying and scoring work.
- **Leases & spectators:** One player operates a rack or bench at a time; idle leases time out after `work.leaseIdleSeconds` (`90s`), or immediately on logout, death, dimension change, walking away, or damage—never losing saved progress.
