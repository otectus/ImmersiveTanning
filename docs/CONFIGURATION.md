# Configuration

Immersive Tanning uses two TOML configuration files on both **Forge 1.20.1** (`ForgeConfigSpec`) and **NeoForge 1.21.1** (`ModConfigSpec`), with identical section names, keys, defaults, and valid ranges across both platforms.

| File | Location | Scope | Changes take effect |
|---|---|---|---|
| **Server config** | `<world>/serverconfig/immersive_tanning-server.toml` | Per world, **synced to clients** on join | Immediately for timings/effects/drops; `/reload` or restart for recipe routing (`[recipes]` and `leatherTackAtBench`) |
| **Client config** | `config/immersive_tanning-client.toml` | Local player presentation & accessibility | Immediately (never affects server scoring or rules) |

> [!TIP]
> To apply the same server settings to every newly created world in a modpack or server, place your configured `immersive_tanning-server.toml` in the instance's `defaultconfigs/` folder.

## Server config (`immersive_tanning-server.toml`)

### `[hides]`

| Key | Type | Default | Effect |
|---|---|---|---|
| `replaceLeatherDrops` | Boolean | `true` | Removes `#immersive_tanning:replaced_by_hides` (`minecraft:leather`, `minecraft:rabbit_hide`) from entities that drop a hide. When `false`, the animal drops both its native leather/rabbit hide and the raw hide. |
| `lootingAddsHides` | Boolean | `false` | Allows each level of Looting to add up to 1 extra hide (`random.nextInt(looting + 1)`). *(In Genetic Animals `NATIVE` mode, Looting belongs to Genetic Animals instead.)* |
| `carcassEnchantments` | List of strings | `["butchery:butcherstouch"]` | Weapons carrying any listed enchantment trigger carcass suppression on `#immersive_tanning:carcass_animals` adults (the same as `#immersive_tanning:carcass_tools`). |

### `[bindingLeather]`

Binding Leather always replaces `minecraft:leather` in recipe ingredients via `IngredientMixin` and in crafting/cooking/stonecutting results via `TanningData`. These toggles cover loot and trades:

| Key | Type | Default | Effect |
|---|---|---|---|
| `replaceLeatherLoot` | Boolean | `true` | Turns vanilla `minecraft:leather` in chests, fishing, and mob loot into `immersive_tanning:binding_leather`. |
| `replaceLeatherInTrades` | Boolean | `true` | Rewrites vanilla leather in villager and wandering trader offers (including Genetic Animals offers) to ask for or pay `immersive_tanning:binding_leather`. |

### `[recipes]`

Changes to `[recipes]` take effect on the next `/reload` or world start.

| Key | Type | Default | Effect |
|---|---|---|---|
| `replaceLeatherEquipmentRecipes` | Boolean | `true` | Disables crafting-table recipes for leather gear that the bench can craft, as well as crafting recipes explicitly named in a bench recipe's `replaces` field. |
| `autoDetectLeatherEquipment` | Boolean | `true` | Automatically converts qualifying crafting recipes for leather armor and `#immersive_tanning:leatherwork_equipment` into bench recipes. |
| `recipeBlacklist` | List of strings | `[]` | Crafting recipe IDs ignored by automatic detection and protected from suppression even if named in `replaces` (keeps both recipes). |
| `modBlacklist` | List of strings | `[]` | Mod IDs whose explicit and automatic bench recipes are disabled and whose crafting recipes stay intact (adding `"iceandfire"` turns off dragon-scale bench recipes). |

### `[tannery]`

| Key | Type | Default | Range | Effect |
|---|---|---|---|---|
| `tanningTicks` | Int | `3600` | `20 – 72000` | Ticks (`3600` = 3 min) a scraped hide steeps in the Tanner's Vat. |
| `vatCapacity` | Int | `4` | `1 – 16` | Maximum hides held simultaneously by one Tanner's Vat. |
| `vatMaxTannin` | Int | `16` | `1 – 256` | Maximum bark/tannin charges stored in a vat. Values below `2` (the cost of a Large Hide) behave as `2`. |
| `barkPerLog` | Int | `2` | `1 – 16` | Bark dropped when stripping a valid log with a Tanner's Knife. |
| `dryingTicks` | Int | `2400` | `20 – 72000` | Ticks (`2400` = 2 min) a committed hide dries on the Tanner's Rack. |

### `[work]`

| Key | Type | Default | Range | Effect |
|---|---|---|---|---|
| `challengeTiming` | Boolean | `false` | — | Enables the optional fleshing timer (`minigames.fleshingTimeSeconds`). When `false`, fleshing has no deadline. |
| `vatTendingCredit` | Double | `0.1` | `0.0 – 0.5` | Share of total tanning time advanced per hide on a slow paddle sweep, once per hide ever (`0.0` = purely visual). |
| `leaseIdleSeconds` | Int | `90` | `10 – 3600` | Seconds of inactivity before a player automatically releases their rack/bench focus lease (work remains saved). |
| `allowAssistedProfile` | Boolean | `true` | — | Allows clients with `focus.assistedProfile = true` to use 1.5× wider cut/hole/seating guides and ±25% wider clean stitch pull bounds. |
| `overrideQualityWeights` | Boolean | `false` | — | Overrides every work pattern's own `quality_weights` with the three global weights below. |
| `cuttingWeight` | Double | `0.25` | `0.0 – 1.0` | Global cutting weight when `overrideQualityWeights = true`. |
| `assemblyWeight` | Double | `0.15` | `0.0 – 1.0` | Global assembly weight when `overrideQualityWeights = true`. |
| `stitchingWeight` | Double | `0.6` | `0.0 – 1.0` | Global stitching weight when `overrideQualityWeights = true`. |

### `[minigames]`

| Key | Type | Default | Range | Effect |
|---|---|---|---|---|
| `fleshingTimeSeconds` | Int | `25` | `5 – 300` | Time allowance in seconds when `work.challengeTiming = true`. |
| `maxAssistTimeMultiplier` | Double | `1.5` | `1.0 – 3.0` | Maximum multiplier granted by `ITanningAssistSource` mods under `challengeTiming`. |
| `maxStationDistance` | Double | `6.0` | `2.0 – 32.0` | Maximum distance in blocks between the player's body and the station being worked. |
| `readyDelayMs` | Int | `1500` | `0 – 10000` | *Legacy 1.2 key; kept for config compatibility, unused in 1.3+.* |
| `timingToleranceMs` | Int | `120` | `0 – 2000` | *Legacy 1.2 key; kept for config compatibility, unused in 1.3+.* |
| `maxLatencyCompensationMs` | Int | `400` | `0 – 5000` | *Legacy 1.2 key; kept for config compatibility, unused in 1.3+.* |

### `[quality]`

Score `50` sits at the exact midpoint between minimum and maximum.

| Key | Type | Default | Range | Effect |
|---|---|---|---|---|
| `minimumDurabilityMultiplier` | Double | `0.8` | `0.05 – 10.0` | Durability multiplier at Integrity `0` (ordinary leather). |
| `maximumDurabilityMultiplier` | Double | `1.2` | `0.05 – 10.0` | Durability multiplier at Integrity `100` (ordinary leather). |
| `minimumEfficacyMultiplier` | Double | `0.85` | `0.05 – 10.0` | Armor and finish-effect multiplier at Workmanship `0` (ordinary leather). |
| `maximumEfficacyMultiplier` | Double | `1.15` | `0.05 – 10.0` | Armor and finish-effect multiplier at Workmanship `100` (ordinary leather). |

### `[finishes]`

All values are **per piece**.

| Key | Type | Default | Range | Effect |
|---|---|---|---|---|
| `suppleSpeedPerPiece` | Double | `0.025` | `0.0 – 1.0` | Supple movement speed bonus (`0.025` = `+2.5%`). |
| `suppleVisibilityPerPiece` | Double | `0.08` | `0.0 – 0.25` | Supple mob detection range reduction (`0.08` = `8%`). |
| `suppleBootsMuffleSteps` | Boolean | `true` | — | Supple boots prevent `STEP`, `HIT_GROUND`, and `SWIM` sculk vibrations. |
| `harnessDurabilityMultiplier` | Double | `1.5` | `1.0 – 10.0` | Harness effective durability multiplier. |
| `harnessRepairMultiplier` | Double | `2.0` | `1.0 – 10.0` | Harness field/bench scrap repair effectiveness multiplier. |
| `hardenedArmorFactor` | Double | `0.75` | `0.0 – 5.0` | Hardened bonus armor as a fraction of the piece's own base armor. |
| `hardenedToughnessPerPiece` | Double | `0.5` | `0.0 – 10.0` | Hardened flat armor toughness added per piece. |

### `[scaleBacked]`

Applies to `#immersive_tanning:scale_backed` armor (e.g., Ice and Fire dragon-scale armor). If `minimumEfficacyMultiplier > maximumEfficacyMultiplier` or `minimumDurabilityMultiplier > maximumDurabilityMultiplier`, scale-backed pieces receive **no** finish or quality effects (logging a warning) rather than falling back to ordinary leather values; hide traits still apply.

| Key | Type | Default | Range | Effect |
|---|---|---|---|---|
| `minimumEfficacyMultiplier` | Double | `0.95` | `0.05 – 10.0` | Workmanship `0` multiplier for piece armor and finish effects. |
| `maximumEfficacyMultiplier` | Double | `1.05` | `0.05 – 10.0` | Workmanship `100` multiplier for piece armor and finish effects. |
| `minimumDurabilityMultiplier` | Double | `0.9` | `0.05 – 10.0` | Integrity `0` durability multiplier. |
| `maximumDurabilityMultiplier` | Double | `1.1` | `0.05 – 10.0` | Integrity `100` durability multiplier. |
| `suppleSpeedPerPiece` | Double | `0.01` | `0.0 – 1.0` | Supple speed bonus per piece (`+1%`). |
| `suppleVisibilityPerPiece` | Double | `0.04` | `0.0 – 0.25` | Supple mob detection reduction per piece (`4%`). |
| `harnessDurabilityMultiplier` | Double | `1.2` | `1.0 – 10.0` | Harness durability multiplier (stacks with Integrity). |
| `hardenedArmorPerPiece` | Double | `0.5` | `0.0 – 10.0` | Hardened flat armor added per piece (scaled by Workmanship). |
| `hardenedToughnessPerPiece` | Double | `0.25` | `0.0 – 10.0` | Hardened flat toughness added per piece (scaled by Workmanship). |
| `allowScrapRepair` | Boolean | `false` | — | Allows Leather Scraps + Awl to patch scale-backed pieces. |

### `[repair]`

| Key | Type | Default | Range | Effect |
|---|---|---|---|---|
| `repairFractionPerScrap` | Double | `0.2` | `0.01 – 1.0` | Share of max durability restored per scrap before Harness multiplier. |
| `leatherPerOffcut` | Int | `3` | `0 – 64` | Produces 1 Leather Scrap for every `N` leather consumed on a bench craft (`0` = none). |

### `[automation]`

| Key | Type | Default | Effect |
|---|---|---|---|
| `enableAutomation` | Boolean | `true` | Exposes item/fluid capabilities on the Tanner's Vat for hoppers/pipes (water, bark, scraped hides in; wet tanned hides out). |

### `[progression]`

| Key | Type | Default | Range | Effect |
|---|---|---|---|---|
| `enableVillagerTrades` | Boolean | `true` | — | Enables Leatherworker, More Villagers Hunter, and Wandering Trader tanning offers and village-made leatherwork. |
| `benchExperience` | Int | `4` | `0 – 100` | XP orbs awarded on tying off a bench craft at overall score `50` (scales `0.5×` at 0 to `1.5×` at 100; `0` disables). |

### `[compat.geneticAnimals]`

Active only when Genetic Animals (`eanimod`) is installed.

| Key | Type | Default | Effect |
|---|---|---|---|
| `enabled` | Boolean | `true` | Enables Genetic Animals hide, tack-at-bench, and equipment preservation integration. (`replaceLeatherLoot` and `replaceLeatherInTrades` still govern Binding Leather independently.) |
| `hideMode` | Enum | `NATIVE` | `NATIVE` converts Genetic Animals' real dropped leather/rabbit hides into hides up to species size; `TANNING` grants fixed species hides to every adult (pigs and woolly sheep included). |
| `leatherTackAtBench` | Boolean | `true` | Routes `eanimod:collar_basic_leather` and `eanimod:bridle_basic_leather` through the Leatherworker's Bench (applies at `/reload` or restart). |

---

## Client config (`immersive_tanning-client.toml`)

Client settings control camera, feel, tooltips, and accessibility without changing server scoring.

### `[tooltips]`

| Key | Type | Default | Effect |
|---|---|---|---|
| `showNumericScores` | Boolean | `true` | Shows `0–100` numeric Integrity and Workmanship next to the grade word on items and HUDs. |

### `[focus]`

| Key | Type | Default | Range / Values | Effect |
|---|---|---|---|---|
| `cameraMode` | Enum | `CINEMATIC` | `CINEMATIC`, `REDUCED_MOTION`, `STATIONARY` | View mode when working at a station (`V` cycles this live). |
| `transitionSeconds` | Double | `0.35` | `0.1 – 1.0` | Camera lean-in/exit glide duration in Cinematic mode. |
| `focusFov` | Int | `0` | `0 – 110` | Override vertical FOV during station shots (`0` uses each station's default framing, ~50–58). |
| `cameraSway` | Boolean | `true` | — | Subtle idle breathing sway while focused (off during strokes and in Reduced Motion). |
| `gestureMode` | Enum | `HOLD` | `HOLD`, `TOGGLE` | Hold mouse/`Space` to drag vs click once to put the tool down and again to lift it. |
| `pointerSensitivity` | Double | `1.0` | `0.25 – 2.0` | Pointer scaling while dragging a tool. |
| `toolSmoothing` | Double | `0.35` | `0.0 – 0.9` | Visual smoothing of rendered tools (`0.0` = instant; server always scores exact cursor path). |
| `handVisuals` | Enum | `HANDS_AND_TOOLS` | `HANDS_AND_TOOLS`, `TOOLS_ONLY` | Shows player arms holding tools or renders tools alone. |
| `armOpacity` | Double | `0.35` | `0.1 – 1.0` | Opacity of working arms/sleeves (tools always remain opaque). |
| `supportingHand` | Boolean | `true` | — | Renders the off-hand steadying hides and panels. |
| `edgeSwitching` | Boolean | `false` | — | Switches to neighboring stations when holding the cursor at the left/right screen edge. |
| `edgeSwitchDelayMs` | Int | `700` | `200 – 3000` | Hover time at screen edge before switching stations. |
| `assistedProfile` | Boolean | `false` | — | Requests the wider guide/pull profile (`work.allowAssistedProfile` must be enabled on the server). |
| `largeTargets` | Boolean | `false` | — | Larger hover boxes, outlines, and markers on station parts. |
| `showHints` | Boolean | `true` | — | Shows bottom instruction guide and keybind footer at stations. |
| `tensionIndicator` | Boolean | `true` | — | Shows the *Slack / Even / Puckered* gauge while pulling thread on the bench. |
| `jadeInFocus` | Boolean | `false` | — | Keeps Jade's block tooltip visible while focused at a station. |
| `favoritePatterns` | List of strings | `[]` | Recipe IDs | Patterns starred (`★`) in the Pattern Book. |

### `[accessibility]`

| Key | Type | Default | Range / Values | Effect |
|---|---|---|---|---|
| `showGrainHints` | Boolean | `true` | — | Draws faint grain direction lines across flesh patches on the Tanner's Rack. |
| `particleAmount` | Enum | `NORMAL` | `NORMAL`, `REDUCED`, `MINIMAL` | Scales station contact flecks, vat bubbles, and drying drips. |
| `highContrastMinigames` | Boolean | `false` | — | Increases outline and guide contrast during station work. |
| `colorblindSafeColors` | Boolean | `false` | — | Uses a blue/orange palette instead of green/red for alignment and tension cues. |
| `largeMinigameMarkers` | Boolean | `false` | — | *Legacy 1.2 setting; use `focus.largeTargets` instead.* |
| `timingCueSounds` | Boolean | `true` | — | Plays subtle confirmation sounds for accepted cuts, panel seats/alignment snaps, and clean stitch tension. |
| `soundCueVolume` | Double | `0.8` | `0.0 – 1.0` | Volume multiplier for station audio cues. |
| `feedbackLabelMs` | Int | `2500` | `500 – 10000` | Milliseconds a finished score breakdown stays visible. |
| `stationNotices` | Boolean | `true` | — | Shows station status and errors stacked above the hotbar; `false` sends them to the vanilla action bar. |
| `noticeSeconds` | Int | `8` | `2 – 60` | Seconds station notices remain visible above the hotbar. |
