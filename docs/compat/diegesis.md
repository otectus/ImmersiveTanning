# Diegesis

Since 1.4.0, [Diegesis](https://github.com/Pocky-l/diegesis) (mod id `diegesis`, the library for in-world block
interfaces) can present the cinematic view at the stations. Nothing is required: without it, or with a release that is
not supported, the mod's own camera shows the stations as it has since 1.3.0. The work is the same either way.

## Supported versions

| | |
|---|---|
| Recommended and tested | Diegesis **1.0.0-beta.19.3** for Minecraft 1.20.1 / Forge, the latest release on 2026-11-25: [Modrinth](https://modrinth.com/mod/diegesis-api/version/TpeJw7Ey) (project `diegesis-api`, `pyljrXOa`), [CurseForge](https://www.curseforge.com/minecraft/mc-mods/diegesis/files/9806962) (project 1790227), [GitHub tag](https://github.com/Pocky-l/diegesis/releases/tag/v1.0.0-beta.19.3) |
| File | `diegesis-forge-1.20.1-1.0.0-beta.19.3.jar`, SHA-1 `4913c7d4a5fceaede85108f549e6c93dbd18b932` (`diegesisJar` checks it) |
| Supported range | `[1.0.0-beta.15,2.0.0-alpha)`; the GameTests run on every Forge 1.20.1 release in it |
| Older releases | left alone: the game starts, the built-in camera is used (beta.13 and beta.14 were run) |

The version strings live in `gradle.properties` (`diegesis_*`); `mods.toml` carries the range as a mod property. The lower
bound is where two things settled: the wire protocol the library still speaks (beta.15), and the client hook sessions
begin through, which moved behind Forge's block-use event in beta.14. The loader itself accepts any version, because it
refuses to start the game over an optional mod that is outside its range. Two sides may have different releases of that
range.

`/immersive_tanning report` says what became of it: not installed, not a supported release, presents the cinematic view,
or failed.

## Who shows the view

| Situation | Shown by |
|---|---|
| Cinematic view, Diegesis installed on the client and on the server | Diegesis |
| `focus.cinematicHost = BUILT_IN` in the client config | the built-in camera |
| Reduced motion, stationary, or no room for a shot | the built-in camera (a cut), or the player's own view |
| Diegesis missing or not supported on either side, or the server is 1.3.0 | the built-in camera |
| The library does not take a view, the server does not admit it, or the library fails | the built-in camera, from where the picture stands |
| Another mod ends the player's session (`Diegesis.close`) | nobody: the view ends, as leaving does |

What a player gets from it: the same framing and glides, with people and animals that stand in the way dissolving, their
character turned to the station, and Diegesis's own care for other camera, zoom and shader mods. Controls, work, results
and leaving are the same.

## How it works

**A host owns the camera and nothing else.** There is one session (`StationFocus`), one screen taking every input
(`FocusScreen`) and one command path, whoever shows the view. `ViewHosts` decides who does; it knows the library only as
the interface `LibraryView`. The code that names Diegesis types is `compat/diegesis/HostedSessions` and
`client/compat/diegesis`, loaded only while a supported release is there, and uses `com.pockyl.diegesis.api` alone.

**The built-in camera does all the moving**: from the eyes to a station, from one of its shots to another, from one
station to the next, and back. Once it stands at the shot the library's camera goes there too, unseen (`CameraMixin` has
the last word while the built-in camera shows the view), and only then does the built-in one let go. It takes over again
from wherever the library's camera stands. The reasons are the library's: until its camera is home again it holds back
uses of every other station's block, and leaving a view must give back control at once; its flights always take time
and, over any real distance, bow; and from one glance to another it goes by way of the scene's own shot. So its own
flights are kept to the shortest it has, 0.01 seconds, and its glances take no time at all.

**The server admits sessions, with a ticket.** The three stations are Diegesis stations named like their blocks: shared,
run by the server, with an empty schema (no slots, tanks, controls, outputs or seats) and rules that refuse whatever a
client sends through the library anyway. Their open condition is false but for a ticket. A client that holds a lease
asks for one (`WorkAction.PRESENT`, checked like any command); the ticket is for that player, station and lease, is used
up by the first request whatever comes of it, and runs out after five seconds. Admission asks again whether the lease is
that one and the player may work there, and the library asks Forge's block-use event, so a claim closes it too. The
lease stays the only permission to work. It ends its session, whichever way it ends; a session that the library ends
ends the view, unless it was handed to the built-in camera first.

**The client begins a session** by posting Forge's block-use event for a station whose open condition holds for that
moment only. Only the event is posted: no use is sent to the server for it, so nothing in hand is used twice. A
station's block used by hand reaches the station itself, as without the library. `FocusScreen` stands over the session
as its child screen, as do chat, the pause menu and JEI's pages; every other screen ends the view as it always has. The
library hides the HUD when a session begins, whatever the scene says; it is put back every frame, unless the player had
hidden it.

**The scene is a camera.** `HostedScenes` writes it from the same shots the built-in camera uses (`StationShots`), each
also as a glance only code looks at, because the library binds a scene when a station first appears and not when it is
opened. There is nothing in it to touch: the hide, the liquor, the panels, the tools and the hands are drawn by the
station's renderer, for everyone around and in both hosts. Blocks never leave the picture (a shot that does not fit is not
used), and neither do world particles, which are the work's own flecks, drips and splashes.

**Failing.** Every call into the library is guarded. A failure turns the library off for the rest of the game and is
logged once; a view open at that moment goes on under the same lease, and the player reads "Diegesis stopped working:
the built-in view goes on". A view the library did not take, or the server did not admit or answer within three seconds,
goes on with the built-in camera without a word; `focus.cinematicHost` need not be touched.

**Network and saves.** The protocol is still 3. `PRESENT` is the last action, so a 1.3.0 server drops it unread and a
1.3.0 client never sends it: 1.3.0 and 1.4.0 play together, with the built-in camera. Diegesis's own channel is optional
on both sides. Nothing about the view is saved.

## What Diegesis added since beta.13

Every entry of the library's changelog from beta.13 (the version the sister mods were pinned to) to beta.19.3, checked
against the released jars and the source at the tag. Sources: the
[changelog at v1.0.0-beta.19.3](https://github.com/Pocky-l/diegesis/blob/v1.0.0-beta.19.3/CHANGELOG.md) and the version
pages linked under each heading (dates are theirs, UTC). "Comes along" needs no code here. "Nothing to apply to" means
that the scenes of these stations have no such thing in them, on purpose: no slots, no tanks, no placed things, no nodes.

### beta.13 (2026-11-18)

[Version page](https://modrinth.com/mod/diegesis-api/version/b6mOc1qU)

| Entry | Here |
|---|---|
| Slot option `idle_highlight` | Nothing to apply to: no slots. Highlights are the work's own, on the part under the pointer. |
| `NodeView.setTooltipItem` | Nothing to apply to: no nodes. The label at the pointer says what will happen, in both hosts. |
| `DiegesisClient.items(buffers)` | Nothing to apply to: no node painters. Items are drawn by the block entity renderers, for everyone. |
| Menu stations go over to neighbouring stations | Not used: neighbours are off. The station keys ask the server for a lease there. |
| `carry_count_facing`; the square on `upright` slots; the count of the stack in the hand | Nothing to apply to: nothing is carried on the library's cursor. |
| Fixed: glint, stack counts, multiblock scenes (2), block light, shallow liquids | Nothing to apply to. |
| Fixed: crash on start with AsyncParticles, its particles fade in front of a station | The crash fix comes along; particles stay (`clear_view.particles` off, they are the work's own flecks). |
| Fixed: claim mods and spawn protection keep a station closed | **Used**: the library asks Forge's block-use event on the server before it admits a session. Tested both ways (GameTest, client tour). |
| Fixed: sliver of the hand under Iris or Oculus shaders | Comes along. |

### beta.14 (2026-11-20)

[Version page](https://modrinth.com/mod/diegesis-api/version/2Jjctpj7)

| Entry | Here |
|---|---|
| Orientation `PLAYER_FREE`, `StationView.turn()` | Not used. The drape, the frame, the liquor and the mat are worked from one side: shots, hit tests and the server's checks are tied to the block's facing (`StationFrame`). A view at the player's own angle would show work that cannot be done from there. |
| Slot options `ghost*`, `NodeView.setGhostItems` | Nothing to apply to. What a station takes is said by the hover label and shown in the material drawer, also in the stationary view. |
| Free placing `right_puts_one`, surface `fill`, `flat_rest`, the `stack_*`, `turn_detent*`, `pick_min`, `grip_blend`, `physics.*` options; calmer piles, picking, flat things, put-down sounds, shrinking; two physics fixes | Nothing to apply to. Where a panel lies decides Workmanship, so it is a checked command, never a free pose. |
| `hud.keep_vignette` | **Kept on**: what warns the player stays. |
| `ItemPose.wanted`, the network format of poses changed | Nothing here sends poses. beta.14 is below the supported range. |
| Forge: the vignette, frost and other whole-screen overlays no longer vanish | Comes along. |
| Fixed: tools that take a right click on a block work on station blocks | **Answered**: the fix moved the hook sessions begin through behind Forge's block-use event, so `DiegesisView.begin` posts that event, and a mod that takes it leaves the built-in view (client tour). |
| Fixed: menu stations (2) | Nothing to apply to. |
| Fixed: what stands on a cleared block, `tinted`, doors lit as a block | Nothing to apply to: no block is cleared, hidden or drawn. |

### beta.15 (2026-11-21)

[Version page](https://modrinth.com/mod/diegesis-api/version/adhKLV3K)

| Entry | Here |
|---|---|
| `Diegesis.addListener`: watch any station, refuse what players do there | Not used in the mod. Nothing in tanning depends on what is done at another mod's station, and at its own the logic already hears and refuses everything. **Tested as a target**: another mod's listener hears sessions come and go, what it allows opens nothing, and one that fails harms nothing (GameTest). |
| `DiegesisClient.addBehavior`: client code beside a station's own | Not used. The stations' own behavior (`registerBehavior`) does what is needed; nothing of Tanning's happens to a player at another mod's station. |
| `StationView.isShiftDown()` | Not used: the work reads its own, rebindable keys. |
| Effect files, particle style files | Not used. Particles and sounds belong to the work: they follow what the server accepted, are seen by everyone, follow the particle setting and are the same in both hosts. Effect files would exist only with Diegesis. |
| `feedback.sounds`, node `feedback` | Not used: the library's sounds are off (`interface.sounds`); the work has its own, with subtitles. |
| `feedback.reactions`, `impact_min_speed`, `feedback.marks` | Nothing to apply to: they react to nodes, placed and carried things. |
| `StationView.shareEffect`, shared reactions, `StationListener.onEffect` | Not used. An effect is played by a client for everyone near, and no station can refuse it; watchers see accepted strokes, which the server relays. A client that sends one changes nothing (GameTest). |
| Scene events `Impact`, `Landed`, `FellOff`, `StreamLanded`, `Submerge`, `Exposed`, `ItemContact` | Nothing to apply to. |
| `clear_view.surface` | Nothing to apply to: blocks are never cleared. |
| `placing.physics.push_out`, `wake`, `fall_ease`; the physics changes | Nothing to apply to. |
| The network format changed: both sides need the same | **Answered**: the lower bound of the supported range. The protocol is the same from here to beta.19.3. |
| A `switch` over `SceneEvent` needs a `default` | Nothing to apply to. |
| Fixed: another mod's own screen no longer flies the camera back behind it | Comes along. |

### beta.16 to beta.19 (2026-11-22 to 24)

Version pages: [16](https://modrinth.com/mod/diegesis-api/version/8eNSb9qb),
[17](https://modrinth.com/mod/diegesis-api/version/1GOVftee),
[17.1](https://modrinth.com/mod/diegesis-api/version/GKMO5H8s),
[18](https://modrinth.com/mod/diegesis-api/version/cralxG9H),
[19](https://modrinth.com/mod/diegesis-api/version/nKqnfv3R)

| Entry | Here |
|---|---|
| 16: stations away from the player, and many in view, cost far less | Comes along. A scene at rest is not drawn at all (`idle_visible` off, no nodes). |
| 16: closing a screen another mod opened over a station no longer leaves the player stuck | Comes along, and **tested**: chat, the pause menu and JEI come and go, also closed in the middle of a tick; another screen ends the view and gives everything back. |
| 17: zoom and FOV mods, the station keeps its own field of view | Comes along. The built-in host keeps its own as before. |
| 17.1: shallow liquids, Satchels at menu stations, ghosts, lectern books | Nothing to apply to. |
| 18: cleared blocks fade, `clear_view.fade` | Not used: walls are never hidden. A shot that does not fit is not used, and the player's own view is. |
| 19: Fabulous book pages, page edges, black faces beside hidden blocks | Nothing to apply to: no pages, no hidden blocks. |
| 19: models of mods that are not installed are not loaded; a station's screen stays where it is clicked | Comes along. |

### beta.19.1 to beta.19.3 (2026-11-25)

Version pages: [19.1](https://modrinth.com/mod/diegesis-api/version/Q2vZNlbI),
[19.2](https://modrinth.com/mod/diegesis-api/version/EY4ClHO6),
[19.3](https://modrinth.com/mod/diegesis-api/version/TpeJw7Ey)

| Entry | Here |
|---|---|
| 19.1: `StationType.Builder.blocks(Supplier)` | Not used: each station is one block. |
| 19.1: crash in `HudSlide.begin` fixed | Comes along (and `hud.slide` is off). |
| 19.1: Souls Combat HUD and the slot row | Nothing to apply to: no slot row. |
| 19.2: thick masses (`tank.mass`, `tank.wall_gap`), `setFloatingClearance`, `tank.inset`, the liquid that showed through its vessel | Nothing to apply to. The vat's liquor, its colour, wake and hides are drawn by `TannersVatRenderer` for everyone around, whoever shows a view; a second liquor for the player at the vat would be another one. |
| 19.3: items of blocks drawn by their block entity show their icon | Nothing to apply to: no items in a scene. |

### Checked against the jars

The public API (`com.pockyl.diegesis.api`, every public and protected member of the published Forge 1.20.1 jars, by
`javap`) has 1,458 members in beta.13 and 1,872 in beta.19.3: **414 added, none removed**. Nothing that was added is
missing from the tables above.

| Step | Added | What |
|---|---|---|
| 13 to 14 | 68 | `PlaceSurface.Fill`, `FlatRest`, `PlacingOptions.Handling`, `PlacingPhysics.FlatPoses`, `pileRides`, `landingSound`, `flush`; `HudOptions.keepVignette`; `SlotBinding.ghost*`, `NodeView.setGhostItems`; `StationView.turn`, `Orientation.PLAYER_FREE`; `ItemPose.wanted` |
| 14 to 15 | 300 | `Diegesis.addListener` and `StationListener` (13 hooks); `DiegesisClient.addBehavior`; `StationView.isShiftDown`, `shareEffect`; `scene.fx.*` (effects, steps, reactions, sounds, marks), `feedback` on scenes and nodes; seven `SceneEvent` records; `ClearViewOptions.Surface`; `PlacingPhysics.Wake`, `pushOut`, `fallEase` |
| 15 to 17.1 | 0 | |
| 17.1 to 18 | 3 | `ClearViewOptions.fade` |
| 18 to 19 | 0 | |
| 19 to 19.1 | 35 | `StationType.Builder.blocks(Supplier)`; `MassLook`, `NodeView.setMass`, `mound`, `setThickness`, `TankBinding.mass`, `wallGap` (the changelog lists thick masses under 19.2) |
| 19.1 to 19.2 | 9 | `NodeView.setFloatingClearance`; `TankBinding.inset`; `MassLook.relief`, `shaped` (one constructor of 19.1 went) |
| 19.2 to 19.3 | 0 | |

## Library behaviour worth knowing

Read in the source of 1.0.0-beta.19.3 (`common/src/main/java/com/pockyl/diegesis/impl`, commit `a76466e`); they are why
the integration is built as it is. Check them when the pin moves.

- A session's camera starts only from a block use on the client (`DiegesisClientRuntime.onUseBlock`, the last listener of
  Forge's event). `Diegesis.open` on the server opens a session, but does not move that player's camera
  (`FocusController.confirm`).
- `beforeUseBlock` consumes uses of station blocks, any mod's, while the camera is at a station or on its way home (then
  but for the one it comes from).
- A flight takes at least 0.01 seconds, and bows by at least 0.12 blocks unless it covers almost no distance (under
  0.0001 blocks) or goes straight up or down (`FocusController.arc`).
- `FocusController` hides the HUD when a session begins, also with `hide_hud` off, and puts back what it found when the
  camera is home.
- A scene is bound when a station first appears on a client: for a session of the player's own, or of somebody else
  there.
- A glance from a glance goes back to the scene's own shot first (`Glance`).
- A screen that is neither the library's nor a registered child ends the session: before the server has answered the
  library steps aside, after it the camera leaves.
- The library turns the player to face the station when a session begins.
- After the block-use event alone, as `DiegesisView.begin` posts it, the library holds back the next
  `ServerboundUseItemOnPacket` until the game's own next block use clears that. Only a mod that sends such a packet
  itself, after a view began and before the player uses any block, could lose one.
- What a client plays through `shareEffect` is passed on by the server to the station's other players (within a rate and
  a size limit); no station can refuse it. It is a look, nothing more.

## Testing it

```
./gradlew diegesisJar                                          # the recommended release in build/compat/, SHA-1 checked
./gradlew runGameTestServer                                    # with it; -PnoDiegesis: without
./gradlew runGameTestServer -PdiegesisRuntime=adhKLV3K         # on another release, by its Modrinth version id
./gradlew runGameTestServer -PdiegesisRuntime=b6mOc1qU -PunsupportedDiegesis    # on one that must be left alone
./gradlew runClient -PsmokeTest                                # HostTour: Diegesis must show the view
./gradlew runClient -PsmokeTest -PbuiltInHost                  # the built-in camera must, with Diegesis installed
./gradlew runClient -PsmokeTest -PnoDiegesis                   # ... and without it
./gradlew runClient -PsmokeTest -PhostLan=25600                # two clients: this one opens its world and watches,
./gradlew runClient -PsmokeTest -PjoinServer=localhost:25600   # this one works (-PjoinHost=built_in: no Diegesis there)
./gradlew build smokeTestJar diegesisJar
python3 tools/packtest/ultima_pack_test.py --diegesis --pack-mods jei-,mezz_config,jade-1.20.1,embeddium-,oculus-
```

`-PrealKeys` adds work with the physical keyboard alone (X11). Development runs load the recommended release, or the one
`-PdiegesisRuntime` names; nothing of it is shipped, and the mod compiles against the oldest supported release.

**Moving the pin.** Read the changelog since, compare the public API of the two jars, set `diegesis_version`,
`diegesis_modrinth_id` and `diegesis_sha1`, then run the GameTests on it and on the oldest supported release, the client
tour with each host, and the two clients. Add a table above for what is new, with what it is used for or why it is not.

## Verification record (1.4.0)

Run on 2026-11-25 on the committed code (`fb48bd1`) with Minecraft 1.20.1, Forge 47.4.23, Java 17 and, in the development
runs, JEI 15.20.0.135. Everything is in `build/diegesis-review/`: `suite.txt` has a line per check, `gametests/` the
logs, `runs/` each client's result, log and screenshots, `api/` the comparison of the jars, and `tools/` the scripts that
ran them. "Tour" is the whole smoke-test client: every station in the focused view with real input, the host tour, and
the tannery played through.

| Check | Result | Evidence (`build/diegesis-review/`) |
|---|---|---|
| GameTests, Diegesis 1.0.0-beta.19.3 | 110 of 110 (95 before the integration) | `gametests/b19.3.game.log` |
| GameTests, each of beta.15, 16, 17, 17.1, 18, 19, 19.1 and 19.2 | 110 of 110 each | `gametests/b15.game.log` to `b19.2.game.log` |
| GameTests without Diegesis | 98 of 98 | `gametests/none.game.log` |
| GameTests with beta.13 and with beta.14 installed | 98 of 98 each: left alone, the built-in camera is used | `gametests/b13.game.log`, `b14.game.log` |
| GameTests with Genetic Animals 0.11.12 (`-PgeneticAnimals`) and beta.19.3 | 121 of 121 | `gametests/genetic-animals.game.log` |
| Tour shown by Diegesis beta.19.3, physical keyboard included | 163 of 163 | `runs/hosted/` |
| Tour shown by Diegesis beta.15, the oldest supported | 163 of 163 | `runs/beta15/` |
| Tour with `cinematicHost = BUILT_IN`, Diegesis installed | 156 of 156 | `runs/builtin/` |
| Tour without Diegesis | 156 of 156 | `runs/absent/` |
| Two clients over a network connection, one working and one watching: both with beta.19.3; beta.15 hosting beta.19.3 and the other way round | all checks on both sides: two sessions, the stroke seen by the watcher, nothing left behind | `runs/lan_both/`, `runs/lan_oldhost/`, `runs/lan_oldguest/` |
| Two clients, Diegesis only on the one that hosts, and only on the one that joins | all checks: the built-in camera where it has to be, no session where there can be none | `runs/lan_guestnone/`, `runs/lan_hostnone/` |
| A 1.4.0 client with Diegesis joining a 1.3.0 game, with and without Diegesis there | all checks: joined, worked and left, shown by the built-in camera | `runs/lan_server130/`, `runs/lan_server130d/` |
| A 1.3.0 client joining a 1.4.0 game that has Diegesis | its own checks: joined, worked and left (its agent leaves before the host can lean in to watch) | `runs/lan_client130/` |
| Reobfuscated jar and beta.19.3 with 24 of the Ultima pack's jars: Embeddium 0.3.31, Oculus 1.8.0, JEI 15.75.0, Jade 11.13.3, BetterThirdPerson, Better Combat, Not Enough Animations, ImmersiveUI, Fancy Block Particles, Brute Force Culling, ModernFix, Curios, Immersive Smithing and Immersive Jewelry 1.3.1, and what they need | tour shown by Diegesis, 157 of 157 | `build/packtest/diegesis-6/` |
| Reobfuscated jar with the pack's own beta.13 and 13 of those jars | tour, 108 of 108: left alone | `build/packtest/diegesis-b13-final/` |
| The glide checks themselves, on a copy where the library glides between a station's shots, as first designed | caught: from the seam to the finished piece it went back by the bench's own shot, 0.053 blocks off the line | `runs/mutant/` |
| Public API of the eleven releases, from the jars as Modrinth publishes them | 1,458 to 1,872 members: 414 added, none removed | `api/summary.txt` |

Both pack-test rows ran the jar `fb48bd1` builds (SHA-256 `7c8c922e…`; each run's `launch.json` lists its files).

What the tour measured in every frame, whoever showed the view: opening, leaving, going to the next station and going to
another shot are one straight glide each (at most 0.0022 blocks back and 0.0041 off the line), the field of view is never
beyond the two it moves between, the HUD is shown and the player's body is not. Chat, the pause menu and a JEI page left
the camera within 0.008 blocks of where it stood. The library made to fail in the middle of a view moved the picture by
0.005 blocks at most.

Not run: a dedicated server process (the network checks used a world opened to the network, both clients on one
machine); the whole Ultima pack; shader packs switched on; Real Camera, Leawind's Third Person, zoom mods and
AsyncParticles, whose handling is Diegesis's own; a claim mod (a listener of the event they use stood in for one).
