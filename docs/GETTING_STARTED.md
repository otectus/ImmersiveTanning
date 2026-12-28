# Getting started

Immersive Tanning replaces generic vanilla leather drops with a hands-on leathercraft loop built around three workstations:

**Hunt → Flesh → Tan → Choose Finish → Make → Maintain**

Instead of opening GUIs, you lean your camera right over the **Tanner's Rack**, **Tanner's Vat**, and **Leatherworker's Bench** to scrape flesh along the hide's grain, steep batches in water and bark, stretch and treat the leather into **Supple**, **Harness**, or **Hardened** finishes, and cut, seat, and stitch equipment piece by piece. Failures never destroy your hides or materials—they only lower craftsmanship scores.

## Requirements

Immersive Tanning **1.4.1** is standalone on **Minecraft Forge 1.20.1** and **NeoForge 1.21.1** and has **no mandatory library or UI dependencies**.

| Platform | Immersive Tanning JAR | Minecraft | Loader | Java | Optional JEI / Jade |
|---|---|---|---|---|---|
| **Forge 1.20.1** | `immersive-tanning-1.4.1.jar` | `1.20.1` (`[1.20.1,1.20.2)`) | Forge `47.0+` (tested on `47.4.23`) | `17` | JEI `15.0+` (`15.20.0.135`), Jade `11.13` |
| **NeoForge 1.21.1** | `immersive-tanning-neoforge-1.21.1-1.4.1.jar` | `1.21.1` (`[1.21.1,1.22)`) | NeoForge `21.1.150+` (tested on `21.1.268`) | `21` | JEI `19.0+` (`19.44.0.403`), Jade `15.0+` |

- **Sides & multiplayer:** Required on **both client and server**, running the same Minecraft/loader edition and matching network protocol (`3`).
- **JEI (optional):** Adds *Tannery* and *Leatherworking* recipe categories, item info pages, and the **Prepare at bench** shortcut.
- **Jade (optional):** Shows live station progress, hide wait reasons, active operator/owner, and output pad status.
- See [Compatibility](COMPATIBILITY.md) for optional integrations with Genetic Animals, Butchery, Ice and Fire, Alex's Mobs, Lycanites Mobs, Farmer's Delight, and more.

## Controls at a station

Using (right-clicking) a station leans your view into the work. **Sneak-using** performs the quick world action without entering the station view (mounting/taking hides, pouring water, adding bark, lifting tanned hides, repeating your last finish, or collecting bench output).

In the station view, hover any part to see a short action label at the pointer and step guidance at the bottom of the screen.

| Control | Default key / input | Action while working at a station |
|---|---|---|
| Primary action | Left-click (or `Space`) | Press and drag tools, click targets, seat the lever, or pick up finished items (`gestureMode` switches Hold vs Toggle) |
| Secondary action | Right-click | Put a held station tool (slicker, cords, paddle) or carried panel down, or cancel an active pull/cut |
| Cycle target | `Tab` / `Shift+Tab` | Jump between remaining flesh patches on the rack, or snap a carried bench panel to its target |
| Move tool | `Arrow keys` | Move the cursor/tool across the work surface (follows flesh grain on the rack and cut/pull axes on the bench) |
| Turn panel / lever | `Q` / `R` (or `Mouse Wheel`) | Rotate a carried bench panel in 15° steps; move the rack tension lever to a slacker (`Q`) or tauter (`R`) detent |
| Finish roughly | `F` | Score and complete fleshing early once at least 30% of the hide is clean |
| Material drawer | `B` | Open a bar of items from your inventory that this station can use; click one to swap it to your main hand |
| Next / previous station | `]` / `[` | Switch focus straight to a neighboring rack, vat, or bench within reach |
| Cycle view mode | `V` | Switch between *Cinematic* (leans in), *Reduced Motion* (cuts straight to view), and *Stationary* (keeps your camera) |
| Open chat | `T` (vanilla Chat key) | Suspends station focus so you can type in chat without losing your spot |
| Leave station | `Esc` (or `E` Inventory key) | Exit the station view (`E` opens your inventory right away; `Esc` closes the material drawer first if open) |

All station-specific bindings live in **Options → Controls → Key Binds** under **"Immersive Tanning (at a station)"** and only activate while focused on a station.

## Your first 10 minutes

![Sunlit tannery workshop equipped with Fleshing Beam, Soaking Vats, and Leatherworker's Bench](/screenshots/docs/immersive-tanning/tannery-workshop-overview.webp "Tanner's workshop uniting Beam fleshing, Vat soaking, and Bench leathercraft.")

1. **Craft the tools and three stations.**
   - Craft a **Tanner's Knife** (1 stick + 1 iron ingot or 1 flint) and an **Awl** (1 stick + 1 iron nugget or 1 bone).
   - Craft a **Tanner's Rack** (7 sticks + 1 string), a **Tanner's Vat** (5 planks + 2 iron ingots), and a **Leatherworker's Bench** (4 planks + 1 string + 1 iron ingot).
   - See [Items and recipes](ITEMS_AND_RECIPES.md) for exact crafting grids.

2. **Collect Bark and Hides.**
   - Right-click oak, spruce, or any log (`#immersive_tanning:bark_sources`) with your **Tanner's Knife** to strip it and gain **Bark** (2 bark per log by default).
   - Hunt animals for raw hides: rabbits and foxes drop **Small Hides** (1 leather), pigs and sheep drop **Medium Hides** (2 leather), and cows, horses, and llamas drop **Large Hides** (3 leather).

3. **Flesh the raw hide on the Tanner's Rack.**
   - Right-click an empty Tanner's Rack while holding a raw hide to drape it over the front beam and lean in.
   - Hold Left-click (or `Space`) and drag the **Tanner's Knife** through the darker flesh patches. Dragging **along the grain lines** clears a patch in one stroke; scraping across the grain takes two. Lift between patches so you do not overwork clean leather or slip off the edge.
   - Once clean (or after pressing `F` at 30%+ coverage), click the clean **Scraped Hide** to pick it up. Its fleshing score sets its **Integrity**.

4. **Steep hides in the Tanner's Vat.**
   - Pour in **1 bucket of water**, scatter **Bark** (1 bark per small or medium hide, 2 bark per large hide), and lower up to 4 **Scraped Hides** into the vat (`Shift-click` to add whole stacks). Order does not matter.
   - Hover the hides on the rim to check remaining time or what a hide waits for. Optionally grab the **paddle** from the rim and drag one slow sweep across the water to speed steeping hides up by 10% (once per hide).
   - Steeping takes 3 minutes (3600 ticks) in world time and continues while you are away. When ready, click the **hook** on the vat to lift your **Wet Tanned Hides**.

5. **Finish and dry on the Tanner's Rack.**
   - Right-click an empty rack with a **Wet Tanned Hide** to lace it into the upper frame.
   - Drag the **tension lever** (or press `Q`/`R`) to pick a finish:
     - **Supple** (slack) — faster movement, quieter around mobs, muffles footsteps on boots.
     - **Harness** (even) — 1.5× durability and 2× field repair effectiveness.
     - **Hardened** (taut) — highest armor and added toughness.
   - Pick up the finish's tool on the rack (the **slicker** for Supple, the **cords** for Harness, or the **burnishing block** for Hardened) and work it across the hide until treated, then click the **lever hub** to seat it.
   - Drying takes 2 minutes (2400 ticks). Click the dry leather to collect 1–3 units of **Supple**, **Harness**, or **Hardened Leather**. *(Next time, sneak-right-click a rack with a wet hide to repeat your last finish in one step.)*

6. **Cut, assemble, and stitch at the Leatherworker's Bench.**
   - Right-click the **Leatherworker's Bench** to lean in and click the **Pattern Book** on the left side of the bench.
   - Pick a piece (for example, Leather Boots), choose your leather finish group, and click **Prepare** (needs finished leather of one finish and trait, plus a **Tanner's Knife** and **Awl** in your inventory).
   - Trace each dashed **cut line** with the knife, lift each freed panel and rotate (`Q`/`R` or scroll) to seat it onto its matching outline on the jig, press the **Awl** through each lit hole pair and pull straight away from the seam into the **Even** tension band, then click to **tie off** the final knot.
   - Click the **output pad** to collect your finished armor or gear plus leftover **Leather Scraps**.

7. **Maintain your gear.**
   - Whenever your leather armor takes wear, either right-click **Leather Scraps** directly onto the damaged piece in your inventory (while carrying an **Awl**), hold right-click with an **Awl** in the field, or click a worn piece onto the bench's mat to stitch a patch. See [Leatherworking and gear](LEATHERWORKING_AND_GEAR.md) for details.
