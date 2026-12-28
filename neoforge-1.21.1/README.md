# Immersive Tanning — NeoForge 1.21.1

Native **Minecraft 1.21.1 / NeoForge 21.1** edition of **Immersive Tanning** (latest published release: **1.4.1**, `immersive-tanning-neoforge-1.21.1-1.4.1.jar`).

Full player and modpack documentation lives in [`../README.md`](../README.md) and [`../docs/README.md`](../docs/README.md).

## Platform specifics (NeoForge 1.21.1)

- **Requirements:** Minecraft `1.21.1` (`[1.21.1,1.22)`), NeoForge `21.1.150+` (`[21.1.150,21.2)`, tested on `21.1.268`), Java `21`. No mandatory external mod dependencies.
- **Optional integrations:** JEI `19+`, Jade `15+`, Farmer's Delight, Ice and Fire, Butchery, Genetic Animals (`eanimod`), Alex's Mobs, Lycanites Mobs, More Villagers, and MCA Reborn.
- **Item data persistence:** Replaces 1.20.1's `immersive_tanning` root NBT compound with strongly typed `DataComponentType`s (`ModDataComponents`: `hide_data`, `leather_data`, `leatherwork_data`, `crafter_id`, `leatherwork_profile`, `durability_carry`, `paused_drying`, `fleshing_work`, `unfinished_job`).
- **Networking:** `CustomPacketPayload` + `StreamCodec` over NeoForge `PayloadRegistrar` version `"3"`. Both client and server must install Immersive Tanning.
- **Datapacks (`pack_format: 34`, `neoforge:data_pack_format: 48`):**
  - Singular vanilla subfolders: `data/<namespace>/recipe/`, `loot_table/`, `advancement/`, `tags/item/`, `tags/block/`, `tags/entity_type/`, `tags/damage_type/`.
  - Reloadable mod directories stay at `data/<namespace>/immersive_tanning/{hide_sources,hide_traits,work_patterns,seam_patterns}/`.
  - Recipe conditions use `"neoforge:conditions"` (`neoforge:mod_loaded`, `neoforge:item_exists`) and `leatherworking` recipe results use `"result": { "id": "<namespace>:<item>" }`.
  - Common tags: `immersive_tanning:binding_leather` is in `#c:leathers`; `immersive_tanning:tanners_knife` is in `#c:skinning_knives`.
- **Events & capabilities:** `HideFleshedEvent` and `LeatherworkStitchedEvent` post on `NeoForge.EVENT_BUS`; vat automation registers `Capabilities.ItemHandler.BLOCK` and `Capabilities.FluidHandler.BLOCK`.

## Building and testing

```bash
./gradlew compileJava
./gradlew build
./gradlew test
./gradlew runGameTestServer
```
