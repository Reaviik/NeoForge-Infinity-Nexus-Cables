## <span style="color:#2DC26B;">` V: 1.1.0`</span>
### <span style="color:#F1C40F;"> **Fix**:</span>
- Entity cable transfers
- Cable configuration GUI no longer pauses the game
### <span style="color:#E67E23;"> **Change**:</span>
- All cables now can be Waterlogging
- Cable configuration and metrics GUIs now close with the inventory key (E)

---

## <span style="color:#2DC26B;">` V: 1.0.9`</span>
### <span style="color:#F1C40F;"> **Fix**:</span>
- Facade render artifacts

---

## <span style="color:#2DC26B;">` V: 1.0.8`</span>
### <span style="color:#F1C40F;"> **Fix**:</span>
- Mekanism-Version-Locked capabilities compat

---

## <span style="color:#2DC26B;">` V: 1.0.7`</span>
### <span style="color:#E67E23;"> **Change**:</span>
- Update compat to Mekanism-Version-Locked-26.1.2-2.11

---

## <span style="color:#2DC26B;">` V: 1.0.6`</span>
### <span style="color:#F1C40F;"> **Fix**:</span>
- Fluid extract clamp

---

## <span style="color:#2DC26B;">` V: 1.0.5`</span>
### <span style="color:#E67E23;"> **Change**:</span>
- Config to disable Reconnection

---

## <span style="color:#2DC26B;">` V: 1.0.4`</span>
### <span style="color:#3598DB;"> **Add**:</span>
- Reconnection faces loop
### <span style="color:#E67E23;"> **Change**:</span>
- Cables filter sistem now can hold more fields

---

## <span style="color:#2DC26B;">` V: 1.0.3`</span>
### <span style="color:#3598DB;"> **Add**:</span>
- Cable metrics: press K to open a per-save metrics screen with operations, moved volume, success rate, average latency and a four-band hop distribution (1-8, 9-32, 33-64, 65+), filtered by channel and Operations/Volume/Latency modes. The screen also lists the 80 slowest cable faces, keeping only the highest-latency sample per face from the last 10 minutes, with latency in microseconds and administrator-only teleport to the source cable. The hop chart names the active metric and shows its unit once, and a 10-minute freshness bar marks the oldest sample with a 5-minute midpoint and an expiry tooltip. Metrics persist as `SavedData`, refresh automatically, can be reset by gamemasters and include a CurseForge feedback button.
- Metrics semantics: attempts include timed calls that move nothing, while operations count only successful transfers; both values match when every call moves resources.
- Hops panel: an info button next to the face switch lists every insert in the selected extract face's network (for redstone, every INSERT output in the network), with its block icon, coordinates and distance; the header shows `Hops: current/max` and clicking a destination closes the GUI and highlights the target block for 10 seconds.
- Facade hitboxes: full facades use the copied state's shape and collision; altered/partial facades use a full block; bare cables keep the slim cable shape.
- Every cable's Mode button now cycles INSERT, EXTRACT and DISABLED, so a face can be disconnected from the network while keeping its physical cable connection. Added a GameTest for disabled item endpoints.
- Added Entity Cables (T1-T4) for transporting players, mobs, dropped items and experience orbs through air endpoints.
- Added entity category toggles (players, mobs, items, XP), entity id/tag filters, signal control, distribution and per-face limits to the cable GUI and Jade tooltip.
- Added per-face `Here` and `Dest` keep limits for entity channels, with a configurable per-tier extraction scan radius.
- Added per-face `All/Passive/Hostile` and `All/Baby/Adult` filter buttons to the entity page, with clearer filter-button tooltips.
- Copyable entities are now recreated with a fresh UUID and added before the original is discarded; players and non-copyable entities fall back to teleport.
- Added global entity filters to the common `[entity]` config: blocked ID deny-list and boss/player/named transfer toggles.
- Added entity channel support to Universal Cables and updated the Universal T1 recipe.
- Added entity cable models, item tints, recipes, loot tables and English/Portuguese translations.
- Added automated GameTests covering entity transfer, ID/tag filters, mob group/age filters, source/destination keep limits, scan radius, overlapping source/destination scans, topology removal, fresh UUID copying and default categories.
- Added wrench shift-attack facade removal with a face-aligned drop.
- Added shift-click/attack entity registry ID copying to the clipboard with an actionbar message.

### <span style="color:#F1C40F;"> **Fix**:</span>
- Redstone INSERT filters are now covered by GameTest through the full network path: DIRECT caps the signal, and `=`, `!=`, `>`, `>=`, `<` and `<=` compare the input against the size value before NEGATE/PULSE/FLIP.
- Redstone EXTRACT faces now apply their comparator and size value to the incoming signal before it joins the network; previously only INSERT faces filtered, so `< 3` or `<= 3` still passed a signal of 9 through to INSERT outputs. Added GameTest coverage for the EXTRACT path.
- Redstone PULSE now emits the filtered signal value for exactly one tick whenever that value changes to a positive value, including between passing values, like an observer; it emits nothing when the filtered result is 0 and no longer emits a false pulse when a cable loads or its face config changes. FLIP now toggles the output on both rising and falling edges.
- Crobrança extra de facade por substituir uma facade existente

### <span style="color:#E67E23;"> **Change**:</span>
- Facades are now all-or-none; legacy partial facades are normalized to a full facade on load.
- Wrench and facade actions only run from the main hand; the configuration GUI opens when they are held in the offhand.
- Breaking a covered cable now drops its cable item plus one facade.
- Facade light/occlusion, redstone conduction, suffocation and view blocking remain cable-like; only shape and collision follow the cover.
- Universal cables now use the shared Mode button's DISABLED option per channel instead of the separate ON/OFF button.

### <span style="color:#BA372A;"> **Removed**:</span>
- Removed per-face facade placement/removal and empty-hand facade removal.

---

## <span style="color:#2DC26B;">` V: 1.0.2`</span>
### <span style="color:#3598DB;"> **Add**:</span>
- Added facades/covers: copy a block appearance with an empty facade and apply it to the whole cable or a single face; states are persisted, synced and safely dropped.
- Added the empty facade recipe (4 iron nuggets + 1 glass -> 4 facades), item model/texture and `en_us`/`pt_br` strings.
- Added no-shift cloning: right-clicking a covered cable with a facade copies the stored facade into the held item.
- Added the `renderCableUnderFacade` client config (default `true`) to render the cable model underneath any facade, including glass covers.
- Added the extract flange (4..12) to the wrench overlay so `EXTRACT` faces remain distinguishable under full facades.
- Added two-step cable breaking: without shift, facades are removed and the cable stays; with shift, the cable and one facade drop normally.

---

## <span style="color:#2DC26B;">` V: 1.0.1`</span>
### <span style="color:#3598DB;"> **Add**:</span>
- Item and fluid cables: added `Keep here`, which keeps a configured amount in the source while extracting (disabled on INSERT faces).
- Item and fluid cables: added `Keep dest`, which keeps a configured amount of each resource in the destination.
- Item and fluid cables: added `Slots`, a comma-separated 1-based slot list that controls source extraction or destination insertion slots.

---

## <span style="color:#2DC26B;">` V: 1.0.0`</span>
### <span style="color:#3598DB;"> **Add**:</span>
- Created

### <span style="color:#843FA1;"> **Version started season 9**</span>