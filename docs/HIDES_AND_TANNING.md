# Hides and tanning

Every piece of Immersive Tanning gear starts as a raw hide that you clean, steep in bark liquor, tension for a finish, and dry before taking it to the bench.

## Raw hides and hide sizes

Animals drop **Small**, **Medium**, or **Large Hides** instead of vanilla leather (baby animals drop none). Larger hides condense multiple units of leather into fewer fleshing jobs:

| Hide size | Leather yield | Vat tannin cost | Flesh patches | Example vanilla sources |
|---|---:|---:|---:|---|
| **Small Hide** | 1 | 1 bark | 3 | Rabbit, fox |
| **Medium Hide** | 2 | 1 bark | 4 | Pig, sheep, goat, wolf, panda, strider |
| **Large Hide** | 3 | 2 bark | 5 | Cow, mooshroom, horse, donkey, mule, llama, trader llama, camel, polar bear, hoglin, sniffer |

- **Looting:** By default (`lootingAddsHides = false`), Looting does not add extra hides. Servers that enable `lootingAddsHides` roll up to one extra hide per Looting level.
- **Keep drops toggle:** Setting `replaceLeatherDrops = false` keeps vanilla leather or rabbit hide next to the raw hide rather than removing it; it does not disable hide drops.
- **Rabbit hides and foreign pelts:** Vanilla `minecraft:rabbit_hide` and skins/pelts from compatible mods (such as Butchery skins, Alex's Mobs kangaroo hide, Alex's Mobs Delight seal leather, NetherEx warphopper fur, and Tameable Beasts racoon fur) can also be mounted directly on the Tanner's Rack as raw hides. Rabbit hides can still be crafted 4:1 into Binding Leather.

## Innate hide traits

Most animals drop plain hides with no extra item metadata (NBT on 1.20.1 / data components on 1.21.1) so they stack freely up to 16. Certain creatures carry an innate **trait** that travels from the raw hide through fleshing, tanning, and finishing into every piece stitched from that leather.

All trait effects act **per equipped armor piece** (and do not grant bonuses on non-armor tack like saddles or horse armor).

| Trait | Strength | Per-piece effect | Built-in sources |
|---|---:|---|---|
| **Heatproof** | `1.0` | -12.5% fire, lava, and modded fire/dragonfire damage (`#immersive_tanning:resisted_by/heatproof`) | Strider, Alex's Mobs straddler & dropbear, NetherEx warphopper fur |
| **Insulating** | `1.0` | -25% freezing and modded cold/dragon-ice damage (`#immersive_tanning:resisted_by/insulating`) | Polar bear, Alex's Mobs bison, moose, tusklin, snow leopard, froststalker, Dragn's Livestock caribou, Lycanites Mobs maug, Butchery polar bear & snow fox skins |
| **Lightweight** | `1.0` | +1.5% base movement speed (`MULTIPLY_BASE` / `ADD_MULTIPLIED_BASE`) | Ice and Fire hippogryph, Alex's Mobs kangaroo (+ kangaroo hide), gazelle, jerboa, Lycanites Mobs epion & balayang, Butchery bat skin |
| **Tough** | `1.0` | +25% durability (stacks multiplicatively with Integrity and Harness) | Hoglin, Alex's Mobs elephant, grizzly bear, komodo dragon, Lycanites Mobs warg & jabberwock, Butchery hoglin & zoglin skins |
| **Water-Resistant** | `1.0` | +5% swim speed and -15% drowning damage (`#immersive_tanning:resisted_by/water_resistant`) | Alex's Mobs crocodile, seal, caiman, platypus, Alex's Mobs Delight seal leather, Butchery dolphin skin |
| **Ironhide** | `1.6` | +40% durability (`tough` at 1.6× strength) | Alex's Mobs rhinoceros, Lycanites Mobs maka alpha & zoataur (drops 2) |
| **Tidehide** | `1.6` | +8% swim speed and -24% drowning damage (`water_resistant` at 1.6× strength) | Alex's Mobs sea bear |

Rare **Trophy Hides** (Large Hides carrying one of the five base traits) are also sold by wandering traders and More Villagers' hunters, or added by loot tables.

## Gathering bark

Use a **Tanner's Knife** on any unstripped log in `#immersive_tanning:bark_sources` (all `#minecraft:logs` by default, including Nether stems and modded logs that support axe stripping):

- Strips the log in place while preserving its rotation axis.
- Gives **2 Bark** (`barkPerLog`) and consumes **1 knife durability** (no wear in Creative).
- Already-stripped logs yield nothing.
- In a vat, **1 Bark = 1 tannin charge**. The tag `#immersive_tanning:tannin_sources` also accepts `#forge:bark`, `#c:bark`, and Farmer's Delight `farmersdelight:tree_bark` (and Farmer's Delight's cutting board accepts the Tanner's Knife for log-stripping recipes).

## Stage 1: Fleshing on the Tanner's Rack

![Scraping fat and membrane off a raw hide draped over the angled wooden Tanner's Beam](/screenshots/docs/immersive-tanning/tanners-beam-fleshing-hide.webp "Scrape hides smoothly along the Tanner's Beam before chemical tanning.")

1. **Mount a raw hide:** Hold a raw hide (or compatible foreign skin) and right-click an empty **Tanner's Rack** to lay it over the front beam and lean in. You need a **Tanner's Knife** anywhere in your inventory (hands, hotbar, or main inventory).
   - If you already have more raw hides in your inventory when the beam is empty, simply click the empty beam target to mount the next hide without leaving the station view.
2. **Follow the grain:** Each hide spawns 3–5 broad patches of flesh depending on size, each with faint grain lines (`accessibility.showGrainHints`).
   - Hold Left-click (or `Space`) and drag the knife smoothly across the patches.
   - Strokes moving **along the grain** clear cells in **one pass**; strokes moving **across the grain** remove half per pass and need a second stroke.
3. **Avoid mistakes:**
   - **Coverage (70% of Integrity weight):** Clearing **97.5%** of the flesh completes the hide automatically so tiny stray edge pixels never stall you.
   - **Control (15% weight):** Keep the blade on the hide; slipping off the outline lowers your control score.
   - **Overworking (15% weight):** Lift the knife between patches! Repeatedly dragging over already-clean hide roughens the surface visually and eats into your overworking allowance (35% idle travel is forgiven before penalty begins).
4. **Optional rough finish & saving work:**
   - Once **30%** of the hide is clean, you can click **Finish roughly** (or press `F`) to complete fleshing immediately at your current score.
   - By default fleshing has **no time limit** (servers can enable `work.challengeTiming`).
   - If you leave the rack or take the raw hide off with sneak-use (`Shift + Right-click` with an empty hand), the exact scraped cells and work history stay saved on the rack or inside the raw hide item.
   - Once finished, the Tanner's Knife takes **1 point of durability**, and the clean **Scraped Hide** waits on the beam until you click it to pick it up.

**Integrity rounding:** Integrity (`0–100`) is rounded to the nearest multiple of `10` (`0, 10, 20, ... 100`) on Scraped Hides, Wet Tanned Hides, and Finished Leather so hides of matching size, trait, and grade stack up to 16 (or 64 for finished leather).

## Stage 2: Steeping in the Tanner's Vat

The **Tanner's Vat** processes batches passively on **world time (`gameTime`)**, so hides keep steeping even when you walk away or the chunk unloads.

![Stirring tanned hides inside dark bark-liquor Tanning Vats lined up beside oak barrels](/screenshots/docs/immersive-tanning/tanning-vat-soaking.webp "Monitor liquor strength and soak cycles inside Oak Tanning Vats.")

### Filling and loading

Right-click the vat (to lean in) or sneak-right-click (quick action) with items in **any order**:
- **Water:** Use a **Water Bucket** on the opening to pour in 1,000 mB of water (1 bucket fills the vat). Use an empty **Bucket** to drain the liquor.
- **Bark:** Click the opening with **Bark** (`#immersive_tanning:tannin_sources`) to add tannin charges (`Shift-click` adds the whole stack up to `vatMaxTannin`, default `16`). The water darkens visibly as tannin increases.
- **Scraped Hides:** Click the opening with **Scraped Hides** (`Shift-click` lowers up to capacity, default `4`).

### How tanning clocks work

- Each hide starts its independent timer (`tanningTicks`, default `3600` ticks = **3 minutes**) as soon as the vat has water and enough tannin for its size (**1** for Small/Medium, **2** for Large).
- Each hide spends its tannin **once when it starts**.
- A Large Hide waiting for a second bark **does not block** a Small or Medium Hide behind it—cheaper hides start immediately whenever enough tannin is present.
- **Draining the vat** discards unspent water and unspent tannin, **pausing** any started hides at their exact elapsed progress. Refilling with water resumes them for their remaining time with **no extra bark spent**.
- Hovering a hide handle on the rim shows its exact state: remaining time, `tanned`, `paused - needs water`, `needs water`, or `needs X more bark`.
- To pull an unfinished hide back out as a Scraped Hide, `Shift-click` its handle on the rim in the station view (or sneak-right-click the vat with an empty hand when no hides are ready). Any tannin already spent by a started hide remains spent.

### Paddle tending

While steeping with water in the vat, click the **paddle** on the rim to pick it up, then hold and drag one slow sweep across the water surface:
- Every currently steeping hide advances by **10% of its total tanning time** (`vatTendingCredit = 0.1`), capped at once per hide ever.
- Waiting, paused, and already-tanned hides are unaffected; untended hides finish at the exact same quality.

### Lifting finished hides and automation

- Click the **hook** on the rim (or sneak-right-click with an empty hand) to lift out **all tanned hides at once** as **Wet Tanned Hides**.
- **Comparators** read how many hides are ready to lift, scaled `1–15` against vat capacity.
- **Hoppers and pipes** (`enableAutomation = true`) can insert water (up to 1,000 mB; fill-only), scraped hides, and tannin sources into item slot `0`, and extract ready Wet Tanned Hides from item slot `1` via standard Forge/NeoForge item and fluid capabilities.

## Stage 3: Choosing a finish and drying on the Rack

![Tanner's Finishing Frame tensioning raw cured hide with Supple, Harness, and Hardened finish options](/screenshots/docs/immersive-tanning/finishing-rack-leather-treatments.webp "Tension wet tanned hides and work their finish treatment on the Tanner's Rack.")

1. **Lace the wet hide:** Right-click an empty **Tanner's Rack** with a **Wet Tanned Hide** to lace it into the upper frame and lean in.
2. **Select the tension detent:** Drag the **tension lever** on the post (or press `Q` / `R`) between the three labelled detents:
   - **Supple** (slack drape)
   - **Harness** (even tension)
   - **Hardened** (stretched taut)
   Changing detents is free until you seat the lever, though switching resets any unfinished treatment progress.
3. **Work the short finish treatment:** Pick up the finish's tool on the rack and drag it across the hide until the treatment is complete (this step is untimed and not scored):
   - **Supple:** Pick up the **Slicker** and smooth across the hide.
   - **Harness:** Pick up the **Cords** and draw them downward to even tension.
   - **Hardened:** Pick up the **Burnishing Block** and press/drag across the hide.
4. **Seat the lever:** Click the **lever hub** (or click the lever handle without dragging) to lock the finish in and start drying (`dryingTicks`, default `2400` ticks = **2 minutes** of world time).
5. **Collect finished leather:** The wet hide drips water droplets early in drying, lightens as it dries, and settles with a sound cue when ready. Click it (or right-click / sneak-right-click the rack) to collect **1, 2, or 3 units** of **Supple**, **Harness**, or **Hardened Leather** matching the hide's size, Integrity, and trait.

**Quick finish & pausing drying:**
- **Sneak-use shortcut:** Sneak-right-clicking (`Shift + Right-click`) an empty rack while holding a Wet Tanned Hide automatically laces it, applies your **last used finish** (defaults to Harness if none yet), and starts drying immediately.
- **Unhooking early:** Clicking the top bar/unhook target in the frame (or sneak-right-clicking with an empty hand) before drying finishes returns the Wet Tanned Hide with its chosen finish and elapsed drying progress stored inside, resuming from where it stopped when re-laced onto any rack.
