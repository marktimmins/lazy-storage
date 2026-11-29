# Screenshots

One shot list for both the **wiki** and the **store pages** (Modrinth, CurseForge). Many shots serve both: the stores
take full-screen images, the wiki usually wants the same scene cropped to just the screen or block that matters.

## How to take them

- **Resolution:** 1920x1080 window. GUI scale **3** (or **Auto**) so screens are big and crisp.
- **World shots:** hide the HUD with **F1**, daylight, a tidy room, looking slightly down.
- **Screen shots:** full screen for the stores; for the wiki, crop to the screen itself with a small margin (the wiki
  column is about 900 px wide, so a cropped GUI reads well at 100%).
- **Client:** a dev client (`./gradlew :fabric:runClient`) with **JEI** for most shots; **Jade** loaded for the
  connector shot. Turn off anything personal (other mods' overlays, coordinates) unless the shot needs it.
- **Files:** PNG, all in **one place: `docs/wiki/images/`** (they sync to the wiki with the pages, and the store
  galleries upload the same files). Recipe views go in `docs/wiki/images/recipes/`; item pictures in
  `docs/wiki/images/items/` are generated (`python scripts/gen_wiki_items.py`), not screenshotted.

**Status (2026-11-29):** all taken and in use on the wiki. Shot 16 is without the drag (a mid-drag shot didn't read
well); `sort-all.png` shows the Sort All tooltip rather than its progress bar (the test network sorted too fast to
catch).

## Round 2: after the multiplayer playtest (2026-11-29)

**Status (2026-11-29):** all taken and in use on the wiki, except R9 (`terminal-crafting-jei.png`, optional; the old
one stays; the crop is unchanged). Extras taken: `smelters-out-of-fuel.png` (a red "Out of fuel" row) and
`rules-name-filter.png` (a `*slab*` name filter), both on the wiki.

The terminal, Chest Manager and rules editor changed since round 1, and there are new features. Same rules as above
(1920x1080, GUI scale 3, PNGs into `docs/wiki/images/` under these exact names, replacing the old file where it
exists). Tell Claude when they're in: the new ones still need adding to the wiki pages.

**What changed everywhere in the terminal:** it's taller (grows with the window), "27,105 items" sits above its
top-left corner, the Deposit arrow points up, and there's a fifth tab (Smelters, furnace icon). So every terminal shot
needs retaking.

Extra setup for this round: a **furnace bank** of 3-4 blast furnaces and a smoker, each with a Storage Connector,
linked to the controller. Give them the **Smeltable** filter, put raw iron/gold and raw meat in the network, and let one
run out of coal so the Smelters tab shows "Out of fuel".

### Retake (the scene changed)

| # | File | What's different now | Where it goes |
|---|---|---|---|
| R1 | `terminal.png` | Taller terminal, the items total above it, up-arrow Deposit, five tabs. Same scene as before (All Items, a recipe in the grid, hovering an item). | ★1. Wiki: Storage Network → The terminal |
| R2 | `terminal-by-category.png` | The **expand / collapse all** chevron button above the terminal (left of Name); new categories (Functional Blocks, Transport, Smeltable...). 3-4 sections open, one collapsed. | ★3. Wiki: Storage Network → Tabs |
| R3 | `terminal-by-chest.png` | Each chest's **front icon now on the left** of its section, only the count on the right. | Wiki: Storage Network → Tabs |
| R4 | `chest-manager.png` | Rows show **#1, #2...**, "Filters: 3" instead of "Filtered", General in green; no smelters in the list. 8+ storages of every role. Mid-drag optional. | ★4. Wiki: Filters and Routing → Chest Manager |
| R5 | `rules-editor.png` | No - / + priority buttons ("Priority: Chest Manager order" line instead). Show 4-6 filters including a **`*slab*` name pattern** (brown) next to an item, a tag and a category; Auto name on (green A). | ★5. Wiki: Filters and Routing → Filters |
| R6 | `rules-item-picker.png` | Same as before, on the new rules editor layout. | Wiki: Filters and Routing → Filters (Adding filters) |
| R7 | `sort-all.png` | The new terminal top: hover Sort All for its tooltip. | ★8. Wiki: Storage Network → Sort All |
| R8 | `settings.png` | The settings screen now has **Terminal sections** (Start expanded / collapsed). | ★10 (optional). Wiki: Configuration → Settings screen |
| R9 | `terminal-crafting-jei.png` | Optional: only the terminal's height changed. | Wiki: Storage Network → Crafting |

Unchanged, no need to retake: `chest-wall.png`, `chest-screen.png`, `chest-upgrades.png`, `chest-colours.png`,
`front-icon-picker.png`, `chest-upgrade-kit.png`, `linking-wand.png`, `connector.png`, `locate.png` and the
`recipes/` views.

### New features (new shots)

| # | File | What to show | Where it goes |
|---|---|---|---|
| N1 | `smelters-tab.png` | The **Smelters tab** with 4-5 smelters: most "Cooking 40%" (green) with their input and fuel icons, one **"Out of fuel"** (red), one switched **Off** (grey power icon). Hover a row so its tooltip shows the slots and the reason. | ★ (new, after ★4). Wiki: Storage Connector → Smelters; Storage Network → Tabs |
| N2 | `smelter-bank.png` | World shot, F1: the furnace bank lit up, a connector on each furnace (teal stripe facing the furnace), chests nearby. | Wiki: Storage Connector → Smelters (top) |
| N3 | `smelter-rules.png` | A smelter's rules editor: status "Smelter: Blast Furnace", role **Filtered**, the **Smeltable** filter, **Keep fuel topped up** and **Collect smelted items** ticked. | Wiki: Storage Connector → Smelters |
| N4 | `filter-options.png` | The rules editor after **clicking a filter**: the list of everything it can be (item, tags, mod, categories), the current one marked `>`, and the tooltip of a long, cut-off tag name. A modded item with many tags shows it off best. | Wiki: Filters and Routing → Changing filters |
| N5 | `wand-wall-link.png` | World shot, HUD on: holding the Linking Wand after **sneak + right-clicking** a wall of chests: every chest outlined in cyan and the action bar saying "Linked 9 touching storages...". | Wiki: Linking Wand → Using it |
| N6 | `terminal-collapsed.png` | Optional: By Category with **every section collapsed** (after the chevron button), showing how compact it gets. | Wiki: Storage Network → Tabs |

### Store gallery order (round 2)

★1 terminal · ★2 chest wall · ★3 By Category · ★4 Chest Manager · ★ Smelters tab (N1) · ★5 rules editor ·
★6 chest screen · ★7 locate · ★8 Sort All · ★9 connector · ★10 settings (optional).

## Build this first

A small storage room you can reuse for most shots:

- A **Storage Controller** in the middle of a wall of **8-9 Lazy Chests**: mixed dye colours and stack tiers (wood,
  iron, gold, diamond, netherite corners), each **labelled** ("Ores", "Wood", "Food", "Tools"...) with a **front icon**.
- One **Storage Connector** on a vanilla **barrel** (or another mod's storage) at the end of the wall.
- The network filled with a few hundred items of 40+ types (ores, ingots, logs, planks, food, tools, enchanted books),
  and a handful of loose items in your inventory.
- Rules on some chests: a Filtered "Ores" chest (`%ores`), a "Diamond" chest with **Auto name** on, one **Overflow**
  and one **General** chest, so the Chest Manager shows every role.

## The shot list

★ = also a store gallery image (★1 is the featured/first image).

### Lazy Chest

| # | File | What to show | Where it goes |
|---|---|---|---|
| 1 | `chest-wall.png` | The finished storage room wall: dyed, labelled chests with front icons and different tier corners. World shot, F1. | ★2. Wiki: Home (top), Lazy Chest (top) |
| 2 | `chest-screen.png` | A Lazy Chest's own screen, 6 rows with a scrollbar (9+ rows of slots), a **Netherite** upgrade so slots show counts like `1024`, the tabs and front icon slot on the left, the Sort / sort-rule buttons above. | ★6. Wiki: Lazy Chest → The chest screen |
| 3 | `chest-upgrades.png` | Close-up of 5 Lazy Chests in a row, one per stack tier (wood → netherite corners), no labels. World shot, F1. | Wiki: Lazy Chest → Bigger slots |
| 4 | `chest-colours.png` | 6-8 chests in different dye colours, labels on. World shot. (Can be cropped from shot 1 if it shows enough colours.) | Wiki: Lazy Chest → In-world interactions |
| 5 | `front-icon-picker.png` | The chest screen with the **icon picker** open (search box with something typed, e.g. "dia"). | Wiki: Lazy Chest → Front icon |
| 6 | `chest-upgrade-kit.png` | Before/after: a vanilla chest with items, then the same chest as a Lazy Chest after the kit. Two shots side by side, or one shot of each. | Wiki: Getting Started → 1 |

### Storage network

| # | File | What to show | Where it goes |
|---|---|---|---|
| 7 | `terminal.png` | The terminal, **All Items** tab, full of varied items, a recipe in the crafting grid (e.g. pistons), the mouse over an item so its tooltip shows "Stored: ...". | ★1 (featured). Wiki: Storage Network → The terminal |
| 8 | `terminal-by-category.png` | The **By Category** tab with 3-4 open sections (Ores, Wood, Food, Tools) and one collapsed. | ★3. Wiki: Storage Network → Tabs |
| 9 | `terminal-by-chest.png` | The **By Chest** tab: several chest sections with their names and front icons. | Wiki: Storage Network → Tabs |
| 10 | `terminal-crafting-jei.png` | The terminal with JEI's recipe view open on a crafting recipe, the mouse over JEI's **+** button. | Wiki: Storage Network → Crafting. Store page "Craft straight from storage" (optional) |
| 11 | `linking-wand.png` | Holding the **Linking Wand** with a controller selected: the link outlines visible on several chests. World shot, HUD on (shows the wand). | Wiki: Storage Network → Seeing your links |
| 12 | `connector.png` | A Storage Connector on a barrel with the **Jade** tooltip showing. World shot. | ★9. Wiki: Storage Network → Other storage |
| 13 | `sort-all.png` | The terminal mid-**Sort All**: the mouse over the Sort All button so its tooltip shows "Sorting 45%" and the button its progress bar. (A messy network, so it runs long enough to catch.) | ★8. Wiki: Storage Network → Sort All |

### Filters, routing and the Chest Manager

| # | File | What to show | Where it goes |
|---|---|---|---|
| 14 | `rules-editor.png` | A chest's **rules editor**: role Filtered, 4-6 filters of different kinds (an item, a tag, a category, an **exact** enchanted book), Auto name on (green **A**), priority set. | ★5. Wiki: Filters and Routing → Filters |
| 15 | `rules-item-picker.png` | The rules editor with the **item picker** open after clicking an empty filter slot, something typed in its search. | Wiki: Filters and Routing → Filters (Adding filters) |
| 16 | `chest-manager.png` | The **Chest Manager** with 8+ storages of every role, ideally **mid-drag** (a row lifted, yellow drop line showing). | ★4. Wiki: Filters and Routing → Chest Manager |
| 17 | `locate.png` | After **Locate**: a chest outlined through walls from a few blocks away, the chat message visible. | ★7. Wiki: Filters and Routing → Chest Manager |

### Setup and reference

| # | File | What to show | Where it goes |
|---|---|---|---|
| 18 | `settings.png` | The settings screen (mods list → Lazy Storage → Config, or Mod Menu). | ★10 (optional). Wiki: Configuration → Settings screen |
| 19 | `recipes/<item>.png` | One JEI recipe view per craftable item: Lazy Chest, Chest Upgrade Kit, Storage Controller, Linking Wand, Range Upgrade, Storage Connector, Iron/Gold/Diamond Stack Upgrade, and the Netherite one at a smithing table. Crop to the recipe. | Wiki: Recipes (one per section) |

### Store gallery order

★1 terminal · ★2 chest wall · ★3 By Category · ★4 Chest Manager · ★5 rules editor · ★6 chest screen ·
★7 locate · ★8 Sort All · ★9 connector · ★10 settings (optional).

Also nice to have for the store page: a 10-20 second clip of **Sort All** tidying a messy network, turned into a GIF.
