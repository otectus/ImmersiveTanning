# FAQ and troubleshooting

## Installation, versions, and datapacks

**Which Minecraft versions and mod loaders are supported?**
Immersive Tanning **1.4.1** is available for **Minecraft 1.20.1 on Forge `47.0+`** (Java 17, `immersive-tanning-1.4.1.jar`) and **Minecraft 1.21.1 on NeoForge `21.1.150+`** (Java 21, `immersive-tanning-neoforge-1.21.1-1.4.1.jar`). Neither edition requires any external library mod.

**Why is my custom 1.20.1 datapack recipe or tag ignored on NeoForge 1.21.1?**
Minecraft 1.21.1 renamed vanilla datapack folders to singular (`data/<namespace>/recipe/` and `tags/item/` instead of `recipes/` and `tags/items/`), NeoForge recipe conditions use `"neoforge:conditions"` (`neoforge:mod_loaded`, `neoforge:item_exists`), and `immersive_tanning:leatherworking` outputs use `"result": { "id": "<modid>:<item>" }` instead of `"item"`. Custom `immersive_tanning/{hide_sources,hide_traits,work_patterns,seam_patterns}/` folders stay identical across both versions. See [Pack authors and API](PACK_AUTHORS.md).

## Hides, drops, and tanning

**Why did animals stop dropping vanilla leather?**
Immersive Tanning replaces leather drops on hide-bearing animals with **Small**, **Medium**, or **Large Hides**. Flesh them on a Tanner's Rack, steep them in a Tanner's Vat with water and bark, finish/dry them on the rack, and cut finished leather 1:1 into **Binding Leather** if you need leather for books or item frames.

**Why isn't there a soaking step before fleshing?**
Preparation is intentionally folded into the rack and vat loop (**Raw Hide → Rack: Flesh → Vat: Tan → Rack: Finish & Dry → Bench: Cut & Stitch**) so you never juggle soaked hide intermediates or tannic powders.

**Why didn't a baby animal drop a hide?**
Baby animals drop no hides by design.

**How do I convert old vanilla leather into Binding Leather?**
Place 1 vanilla leather anywhere in a crafting grid (`1:1` shapeless) to turn it into **Binding Leather**. You can also cut any **Supple**, **Harness**, or **Hardened Leather** into Binding Leather 1:1.

**Why can't I craft leather armor or a saddle on a crafting table?**
Leather armor, leather horse armor, saddles, and qualifying modded leather gear are routed through the **Leatherworker's Bench**. Server admins or pack makers can restore crafting recipes with `recipes.replaceLeatherEquipmentRecipes = false`, `recipes.recipeBlacklist`, or `recipes.modBlacklist` in `immersive_tanning-server.toml`.

## Tanner's Rack and Tanner's Vat

**Why do some flesh patches take two strokes to clear?**
Dragging the Tanner's Knife **along the grain lines** clears flesh in one pass; dragging across the grain removes half per pass. Keep `accessibility.showGrainHints = true` (default) to see faint grain lines on each patch.

**Can I stop fleshing or drying halfway and take the hide off?**
Yes. Sneak-right-click (`Shift + Right-click`) the rack with an empty hand (or click the unhook bar in the drying frame) to pick up a half-scraped Raw Hide or an unfinished Wet Tanned Hide—it stores your progress inside the item and resumes when mounted again.

**Why won't my hide in the Tanner's Vat start tanning?**
Hover the hide handle at the rim of the vat (or sneak-right-click the vat with an empty hand) to see the exact reason:
- **Needs water:** Pour in 1 bucket of water.
- **Needs bark:** Small and Medium Hides need **1** bark each; Large Hides need **2** bark.

**Does the vat still work when I walk away or unload the chunk?**
Yes. Both vat tanning and rack drying track **world time (`gameTime`)**, so progress catches up automatically when the chunk is visited again.

**How do I quickly dry hides with the same finish every time?**
Hold a **Wet Tanned Hide** and sneak-right-click (`Shift + Right-click`) an empty **Tanner's Rack**. It laces the hide, selects your last used finish, and starts drying right away.

## Leatherworker's Bench and repair

**How do I make bench controls easier or turn off camera swoops?**
Press **`V`** while working at a station to switch between *Cinematic*, *Reduced Motion*, and *Stationary* views. In `config/immersive_tanning-client.toml` (or **Mods → Immersive Tanning → Config** if enabled), you can also set:
- `focus.gestureMode = "TOGGLE"` so a single click starts and ends a cut or stitch without holding the button.
- `focus.assistedProfile = true` for 1.5× wider cut/hole/seating tolerances and a wider clean stitch pull band (same max quality).
- `focus.largeTargets = true` and `accessibility.colorblindSafeColors = true` for larger hit targets and blue/orange guides.

**Why is a panel locked with "Seat [part] first" during assembly?**
Complex blueprints like Boots and Saddles enforce structural build order (`depends_on`)—for example, boot soles must be seated before uppers, and saddle flaps/straps before iron hardware. Hover the locked panel to see which piece needs to go down first.

**What happens if I mess up a stitch or break the bench mid-craft?**
- **Bad stitch:** Before puncturing the next hole pair, click the last completed hole pair to **loosen** and redo it (up to 3 times per stitch, capped at 95% quality).
- **Bad job overall:** Failures never destroy materials—poor work just lowers Workmanship. Before your first cut you can **Cancel** for a 100% refund; after the first cut you can **Take the workpiece** as an **Unfinished Leatherwork** item and resume on any bench. Breaking the bench drops the exact materials or workpiece safely.

**Why won't Leather Scraps repair my dragon-scale armor?**
Armor in `#immersive_tanning:scale_backed` (such as Ice and Fire dragon-scale armor) cannot be patched with Leather Scraps by default—repair it on an anvil with its own dragon scales. Servers can allow scrap repair by setting `scaleBacked.allowScrapRepair = true`.

## Compatibility and multiplayer

**Why didn't Genetic Animals pigs or woolly sheep drop hides?**
In Genetic Animals' default **`NATIVE`** mode, Immersive Tanning converts the skin the animal actually dropped—and Genetic Animals' pigs, wool-coated sheep/llamas, and burning animals drop no skin by design. To give every adult its species' hide instead, set `compat.geneticAnimals.hideMode = "TANNING"` in `serverconfig/immersive_tanning-server.toml`. See [Compatibility](COMPATIBILITY.md).

**Why didn't a cow or pig drop a hide when killed with a Butchery cleaver?**
Weapons in `#immersive_tanning:carcass_tools` (or enchanted with `butchery:butcherstouch`) produce a Butchery carcass instead of a direct hide on `#immersive_tanning:carcass_animals` adults. Skin the carcass on Butchery's hook and mount the resulting skin on a **Tanner's Rack**. *(For Genetic Animals mobs, hides are only skipped if Butchery actually spawns a carcass item at death.)*

**Why did my camera jump back to my normal first-person view with a notice?**
Another camera, shader, or first-person mod moved the camera while Immersive Tanning tried to hold its station shot. Immersive Tanning automatically falls back to **Stationary** mode for that session so the work stays completely playable.

**Why can't my friend finish the hide or bench job I started?**
Racks and benches belong to whoever started working them so teammates cannot accidentally overwrite your score or take your materials. Click **Hand off** in the top-right corner of the station view to let the next player take over.

**Why does multiplayer reject a 1.2 client on a 1.3/1.4 server?**
Immersive Tanning 1.3.0+ uses network protocol **`3`** for server-authoritative hands-on stations. Both client and server must run `1.3.x` or `1.4.x` (ideally matching `1.4.1`) on the same Minecraft and loader edition.

## Reporting a problem

When opening an issue or bug report, please include:

1. Output from **`/immersive_tanning report`** (and **`/immersive_tanning inspect <entity>`** if the issue involves entity hide drops).
2. Your Minecraft version (`1.20.1` or `1.21.1`), Forge or NeoForge version, Immersive Tanning version (`1.4.1`), and relevant mod list (especially Genetic Animals, Butchery, Ice and Fire, ModernFix, FastSuite, or camera mods).
3. Any edits in `serverconfig/immersive_tanning-server.toml`, `config/immersive_tanning-client.toml`, or custom datapacks.
4. `logs/latest.log` showing any warnings or errors (invalid hide sources and work patterns are logged and listed in `/immersive_tanning report`).
