# Leatherworking and gear

Once hides are tanned and dried into finished leather, the **Leatherworker's Bench** turns that leather—and optional auxiliary components—into wearable armor, saddles, horse armor, and compatible modded equipment.

## The three finishes

Every finish gives equipment a distinct gameplay role. **All effects apply per piece** (no full-set threshold required), so mixing finishes on different armor slots works naturally.

![Three distinct tanned leather finishes displayed side by side across armor stands](/screenshots/docs/immersive-tanning/three-leather-quality-finishes.webp "Raw, Bark-Tanned, Waxed, and Oiled leather treatments give distinct stats and visuals.")

| Finish | Identity | Per-piece effect (ordinary leather) | Finish color |
|---|---|---|---|
| **Supple** | *Light & Quiet* | `+2.5%` movement speed; mobs notice you from `8%` less far (multiplicative across pieces); Supple **boots** silence footsteps, landings, and swimming from sculk sensors & Wardens | Light tan (`#D8AE72`) |
| **Harness** | *Rugged & Repairable* | `1.5×` effective durability; field & bench scrap repairs restore `2×` as much durability | Warm russet (`#9C5A30`) |
| **Hardened** | *Protective* | `+75%` of the piece's own base armor + `+0.5` armor toughness per piece (roughly chainmail-tier, never iron) | Dark brown (`#5A3620`) |

- **Armor dyeing:** Leather armor stitched at the bench starts dyed in its finish's natural shade, and can still be dyed normally in a crafting grid or cauldron.
- **Record-only items:** Non-damageable, non-armor items (such as vanilla **Saddles**, **Leather Horse Armor**, and Genetic Animals collars/bridles) still record their finish, Integrity, Workmanship, and crafter name as provenance on the item tooltip, without adding armor, durability, or trait combat buffs.
- **Scale-backed armor:** Third-party armor built from metal/scales over a leather backing (such as Ice and Fire dragon-scale armor in `#immersive_tanning:scale_backed`) receives lighter finish and quality modifiers (`scaleBacked` config). See [Compatibility](COMPATIBILITY.md).

## Quality scores and grades

Finished equipment carries two 0–100 craftsmanship scores:

![Tooltip highlighting Masterwork leather armor quality rating, traits, and Crafter signature](/screenshots/docs/immersive-tanning/masterwork-leather-armor-stats.webp "High tanning and stitching precision imbues leather armor with extra toughness and traits.")

- **Integrity** (from fleshing on the rack, averaged across the leather units used): scales **effective durability** linearly from `0.8×` (at 0) to `1.2×` (at 100), centered on `1.0×` at 50. Durability scaling applies per hit with fractional carry, so **Unbreaking** and **Mending** enchantments stack normally on top.
- **Workmanship** (from cutting, assembly, and stitching on the bench): scales **base armor** and **finish effects** (Supple speed/stealth, Hardened extra armor & toughness) linearly from `0.85×` (at 0) to `1.15×` (at 100), centered on `1.0×` at 50.

Hold `Shift` while hovering a finished piece to inspect its exact durability %, finish bonuses, trait effects, and crafter name.

The **overall grade** shown in the item's title is the rounded average of Integrity and Workmanship:

| Score range | Grade | Tooltip color |
|---|---|---|
| `0 – 34` | **Crude** | Gray |
| `35 – 69` | **Standard** | White |
| `70 – 89` | **Fine** | Aqua |
| `90 – 100` | **Masterwork** | Gold |

For example, a Hardened Leather Chestplate (3 base armor) with Integrity 100, Workmanship 100, and Tough trait yields `3 × 1.15 × 1.75 = 6.04` armor, `+0.58` toughness, and `1.2 × 1.25 = 1.50×` durability.

Villager-crafted and looted leatherwork uses a randomized spread (mean `66`, standard deviation `16`, clamped `15–98`). Player-made pieces are 100% skill-based.

## Using the Leatherworker's Bench

Right-click the **Leatherworker's Bench** to lean in and begin crafting. Make sure you carry a **Tanner's Knife** and an **Awl** in your inventory (hands, hotbar, or main inventory) plus the required leather and auxiliary materials.

### 1. Choose a pattern in the Pattern Book

![Leatherworker's Bench Pattern Book interface displaying filter tabs and armor pattern blueprints](/screenshots/docs/immersive-tanning/leatherworkers-pattern-book-screen.webp "Browse craftable blueprints, leather finish groups, and work summaries in the Pattern Book.")

Click the **Pattern Book** sitting on the left of the bench:
- **Sorting & filtering:** Craftable patterns appear first. Filter by **All**, **Armor**, **Tack**, **Other**, or **★ (Favorites)**, or type in the search box.
- **Variant labels:** When multiple items share a hover name (such as Ice and Fire's 12 dragon-scale armor colors), the book appends the variant name (e.g., `(Red)`).
- **Leather groups:** All leather used in one piece must share the **same finish and innate trait** (no mixing Supple and Hardened, or plain and Tough, inside one piece). When you carry leather of different Integrity scores within the same group, the bench automatically picks the **highest-Integrity leather first** and shows the averaged Integrity before you commit.
- **Actions:** Click **Prepare** (or double-click a row / press `Enter`) to lay the leather and components onto the mat. **Repeat last** / **Make another** prepares the previous pattern with the same leather finish and trait. **Recipes** opens JEI for that piece (and JEI pages also offer a **Prepare at bench** button while focused at a bench).

### 2. Cut the panels (`Cut`)

![Trimming armor panels out of cured hide cleanly atop the Leatherworker's Bench](/screenshots/docs/immersive-tanning/leather-pattern-cutting-bench.webp "Cut precise panel silhouettes using shears and knives at the Leatherworker's Bench.")

- Hold Left-click (or `Space`) and drag your **Tanner's Knife** along each dashed cut line starting from its arrow, one active cut at a time.
- You can lift the knife and resume from where the cut stopped.
- Staying close to the dashed line raises your cutting score; stray cuts outside the tolerance leave rough marks and lower cutting quality.

### 3. Seat the panels (`Assemble`)

- Once all panels are freed, lift each panel from the back edge (or side tray for **Iron Hardware**, such as on saddles) and drag it onto its matching outline on the jig.
- Rotate carried panels in 15° steps using **`Q` / `R`** or the **Mouse Wheel** (or press `Tab` while carrying to snap to target alignment).
- Some blueprints enforce structural `depends_on` ordering (for example, boot soles before uppers, or saddle straps before iron hardware); hovering a locked panel names which prerequisite piece must be seated first.
- A green (or colorblind-safe blue) snap preview and subtle audio cue play when the panel is within position and rotation tolerance. Release to seat it.

### 4. Stitch the seams (`Stitch`)

![Sewing fitted leather armor seams together with awl and waxed thread on the bench](/screenshots/docs/immersive-tanning/leather-seam-stitching.webp "Punch eyelets and stitch tight seams to maximize finished leather armor grade.")

- Position your **Awl** over the lit hole pair and press Left-click (or `Space`) to puncture the leather.
- Keep holding and draw the thread **perpendicularly away from the seam** along the pull arrow until the thread and tension gauge enter the **Even** zone (`Pull min` to `Pull max`), then release.
  - **Slack** (too short): leaves a loose stitch and reduces quality.
  - **Even** (inside the sweet spot, best at ideal pull): closes cleanly for full stitch score.
  - **Puckered** (pulled too far): over-tightens and reduces quality.
- **Fixing a mistake:** Before puncturing the next hole pair, you can click the last completed hole pair to **loosen** and redo that stitch—up to **3 times** per stitch, capped at 95% stitch quality.

### 5. Tie off and collect (`Tie`)

- After the last stitch, click the **Tie off** prompt to finish the piece.
- The **Workmanship** score is computed from weighted cutting (30%), assembly (20%), and stitching (50% by default for built-in patterns; 25% assembly / 75% stitching for repair patches).
- Your tools take **1 point of durability** (knife if cuts existed, awl once per piece), you receive **experience orbs** (`4 XP` base at overall score 50, scaling `0.5×` at 0 to `1.5×` at 100), and the finished piece—plus leftover **Leather Scraps** (`1` per `3` leather used by default) and any crafting container remainders—appears on the **output pad** to the right.
- Click the output pad (or click **Collect**, or sneak-right-click the bench) to move everything into your inventory. If your inventory is full, whatever fits moves and the rest stays safe on the pad.

## Built-in bench blueprints

| Pattern | Leather | Auxiliaries | Panels | Cuts | Stitches | Structural notes |
|---|---:|---|---:|---:|---:|---|
| **Boots** | 4 | — | 6 | 6 | 12 | Left & right boots: soles → uppers → ankle cuffs |
| **Helmet** | 5 | — | 4 | 4 | 11 | Left/right crown, brow band, chinstrap |
| **Chestplate** | 8 | — | 4 | 4 | 12 | Front/back torso, shoulder yoke, side lacing gusset |
| **Leggings** | 7 | — | 3 | 3 | 14 | Left/right legs, waistband (curved rise, inseams, outer seams) |
| **Saddle** | 5 | 1 iron ingot, 2 string | 5 | 4 | 14 | Seat → left/right flaps → girth strap → iron hardware tray |
| **Leather Horse Armor** | 7 | — | 4 | 4 | 13 | Head chamfron, neck crinet, left/right flanks |
| **Strap / Tack** | varies | varies | 2 | 2 | 8 | Strap + keeper (used for Genetic Animals collar & bridle, belts, harnesses) |
| **Generic Wrap** | varies | varies | 2 | 2 | 8 | Front + back fallback for modded equipment without a specialized pattern |
| **Repair Patch** | 0 (scraps) | 1–8 Leather Scraps | 1 | 0 | 8 | Seating & stitching a patch over a damaged piece (no cutting step) |

## Unfinished Leatherwork and job safety

- **Cancel before cutting:** Clicking **Cancel** before making the first cut refunds 100% of your leather and auxiliary materials directly.
- **Unfinished Leatherwork:** Once cutting has started, clicking **Take the workpiece** packs the entire job (materials, pattern, cuts, seated panels, and stitches) into an **Unfinished Leatherwork** item. Hold it and right-click any Leatherworker's Bench to resume right where you left off.
- **Leaving, death, or breaking:** Leaving the bench, logging out, dying, or breaking the bench block never destroys materials: an unstarted job drops its exact ingredients, a started job drops as an Unfinished Leatherwork item, and the output pad drops its contents.
- **Recipe recovery:** If a datapack reload removes a pattern or a progression gate blocks a job mid-craft, a **Recover materials** button returns the held materials whole.

## Maintaining gear (field & bench repair)

Leatherwork can be patched with **Leather Scraps** and an **Awl**—preserving **all enchantments, finish, Integrity, Workmanship, trait, dye color, and crafter name**:

1. **Inventory quick-patch:** Pick up **Leather Scraps** on your cursor and **right-click** a damaged leather piece in any inventory screen (an Awl must be somewhere in your inventory). Consumes 1 scrap and 1 awl durability.
2. **Field Awl repair:** Hold an **Awl** in your hand and hold right-click (`1.2` seconds) while carrying Leather Scraps to patch the most worn leather piece you are currently wearing (head, chest, legs, feet, or offhand).
3. **Bench patch:** Hold a damaged leather piece and click the mat on an idle **Leatherworker's Bench** (with Leather Scraps in your inventory). It takes up to **8 scraps** at once, seats a repair patch, and stitches 8 quick seams—awarding the full repair across all consumed scraps with 1 awl wear total.

Each scrap restores **20% of maximum durability** by default (`repairFractionPerScrap = 0.2`), doubled to **40% per scrap** on **Harness** pieces. Vanilla leather armor (and items in `#immersive_tanning:field_repairable`) can also be scrap-repaired even without bench metadata (NBT on Forge 1.20.1 / data components on NeoForge 1.21.1). **Scale-backed** armor (dragon-scale armor) cannot be repaired with scraps by default—mend it on an anvil with its own scales instead.

## Views, multiplayer, and accessibility

- **One operator, unlimited watchers:** One player operates a Tanner's Rack or Leatherworker's Bench at a time (anyone can share a Tanner's Vat). Other players who click an occupied station lean in as **watchers** and see live tool poses, strokes, and progress. Use the **Hand off** button if you want another player to take over your active hide or bench job.
- **Three camera modes (`V`):** *Cinematic* smoothly glides into each station view; *Reduced Motion* snaps cleanly without camera travel or idle breathing sway; *Stationary* keeps your normal first-person camera while highlighting larger interaction targets. (If another camera mod moves the camera while focused, Immersive Tanning automatically falls back to *Stationary* mode.)
- **Accessibility options (client-only; never alter scoring):** Toggle gesture mode (`TOGGLE` vs `HOLD`), `toolsOnly` hands hiding, `armOpacity`, `assistedProfile` (1.5× wider cut/hole/seat guides and ±25% wider stitch pull band, when allowed by the server's `work.allowAssistedProfile`), `largeTargets`, `colorblindSafeColors` (blue/orange instead of green/red), `highContrastMinigames`, `tensionIndicator`, `stationNotices`, and subtitles on every station sound.
