# Controls

## In the world

| Input | Target | Action |
|---|---|---|
| Right-click (holding anything) | Lazy Chest | Open it |
| **Sneak +** right-click with ender pearl | Lazy Chest | +1 row (9 slots) |
| **Sneak +** right-click with a Stack Upgrade | Lazy Chest | Bigger slots (x2 to x16) |
| **Sneak +** right-click with dye / sponge (dry or wet) | Lazy Chest | Colour / remove colour |
| **Sneak +** right-click with named name tag | Lazy Chest | Label it |
| **Sneak +** right-click with Chest Upgrade Kit | Vanilla chest | Convert it to a Lazy Chest, keeping its contents (a double chest needs 2 kits) |
| Right-click | Storage Controller | Open the terminal |
| **Sneak +** right-click with Range Upgrade | Storage Controller | Extend link range (up to 3) |
| Place a Lazy Chest or Connector touching a controller or linked block | | Auto-link it to that network |
| Place a Storage Connector against a block | Any inventory | The connector faces that block |
| Right-click | Storage Connector | Open its rules (filters, role, priority, name) |

## In the Lazy Chest screen

| Input | Action |
|---|---|
| Click the title ✏️ | Rename (Enter = save, Esc = cancel, empty = remove label) |
| Tabs on the left | Switch between the chest's items and its [rules](Filters-and-Routing.md) (hopper icon) |
| **Sort** button (bars icon above the panel) / middle-click over chest slots | Sort the chest. To use another key, bind **Sort Lazy Chest** in Options → Controls → Key Binds → **Lazy Storage** (unbound by default, which means middle-click); a keyboard key works anywhere in the chest screen. |
| Sort-rule button (above the panel) | Cycle Name → Mod → Count → Type |
| Click the front icon slot (on its own, right of the panel, on both tabs) holding an item | Show that item on the chest front (nothing is used up) |
| Click the front icon slot empty-handed | Choose any item for the chest front from a searchable list |
| Right-click the front icon slot | Auto → Off; Off or a chosen item → back to Auto |
| Shift + click | Quick-move a stack |
| Shift + click and drag | Quick-move every stack you drag over |
| Mouse wheel / drag scrollbar | Scroll a chest with more than 6 rows |
| Click a slot holding more than a stack | See [Bigger slots](Lazy-Chest.md#bigger-slots) |

**Shift + drag and Mouse Tweaks:** the Lazy Chest screen and the controller terminal have shift + drag built in, so
you don't need another mod. If [Mouse Tweaks](https://modrinth.com/mod/mouse-tweaks) is installed, Lazy Storage lets
it handle shift + drag over normal slots (chest and inventory) instead; dragging over the terminal's item grid is
always Lazy Storage's own. Mouse Tweaks' scroll-wheel item moving is off in Lazy Chest screens, since the wheel
scrolls the chest there.

## Linking Wand

| Input | Action |
|---|---|
| Right-click a Storage Controller | Select it (the wand glows). Sneaking works too. |
| Right-click a Lazy Chest or Storage Connector | Link it, or unlink it if it's already linked |
| Sneak + right-click a Lazy Chest or Storage Connector | Link it **and every storage touching it** (a whole wall, up to 256), or unlink them all if they were all linked already |
| Sneak + right-click the air | Clear the wand |
| Hold it | Outline the selected controller (gold) and its linked chests and connectors (cyan) through walls |

## Storage Controller terminal

| Input | Action |
|---|---|
| Left-click an item | Take a full stack onto the cursor |
| Right-click an item | Take half a stack onto the cursor |
| Shift + left-click an item | Take a full stack into your inventory |
| Shift + drag over items | Take a full stack of each item you pass over |
| Ctrl + left-click an item | Take one into your inventory |
| Ctrl + Shift + left-click an item | Take as many as fit into your inventory |
| Left-click the grid holding an item | Store all of it |
| Right-click the grid holding an item | Store one |
| Shift + click in your inventory | Store that stack |
| Shift + drag over your inventory | Store each stack you pass over |
| **Deposit** (arrow icon, by the "Inventory" label) | Store your inventory except the hotbar |
| **Only stored** (funnel icon, right of Deposit) | Toggle: Deposit only stores item types the network already holds (green when on, remembered) |
| Type (the search box is selected when the terminal opens) | Filter (`word` for name or enchantment, `@mod`, `#tag`, `$tooltip`, `-word` to leave out). Right-click the box to clear it. Esc closes. |
| ⌨ / E button (next to the search box) | Switch between **typing mode** (default: search selected on open, E types an "e") and **inventory-key mode** (E closes the terminal; click the search box to type) |
| Name / Count / Mod button | Change the order shown |
| Mouse wheel / drag scrollbar | Scroll |
| Tabs on the left | Switch between **All Items**, **By Category**, **By Chest**, the **Chest Manager** and **Smelters** |
| Click a section header (By Category, By Chest) | Collapse / expand that section |
| Shift + click a section header, or the chevron button above the terminal | Collapse / expand every section |
| Click a section (By Chest) holding an item | Store it straight into that chest, whatever its filters |
| **Sort All** button (bars icon above the terminal; shows a progress bar while sorting) | Reorganise the whole network by its rules (see [Sort All](Storage-Network.md#sort-all)) |

## Terminal crafting grid

| Input | Action |
|---|---|
| Recipe book button (under the grid) | Open the vanilla recipe book. Click a recipe to fill the grid from storage (Shift: as many as possible). |
| JEI / EMI / REI **+** | Same as the recipe book (Shift: as many as possible) |
| Click the result | Craft once; the grid refills from storage |
| Shift + click the result | Craft everything in the grid (results go to your inventory, then the network), then top the grid back up |
| Shift + click a grid slot | Put it back into the network |
| **×** button | Put the whole grid back into the network |
| R / U over a terminal item (JEI, EMI, REI) | Show its recipes / uses |

## Chest Manager (controller terminal tab)

| Input | Action |
|---|---|
| Click a row | Edit that storage's rules (**Back** returns here) |
| Drag a row up or down | Change its priority (within its role; #1 fills first) |
| Click the sort icon on a Lazy Chest's row | Sort that chest (same as its own **Sort** button) |
| Click the target icon on a row | Locate the storage: highlighted through walls for 10 seconds |
| Type | Filter the list by name |

## Smelter rules (rules screen of a connector on a furnace)

| Input | Action |
|---|---|
| Role button | General (fuel and output only) → Filtered (takes items to cook) → Manual (off) |
| **Keep in stock** - / + (Filtered) | Step the stock limit: Off, 16, 32, 64 ... 8192 |
| Checkboxes | **Add fuel when needed**, **Collect smelted items**, **Full batches only** (Filtered) |

## Smelters (controller terminal tab)

| Input | Action |
|---|---|
| Click a row | Edit that Smelter's rules (**Back** returns here) |
| Click the power icon | Switch it off (Manual) or back on |
| Click the target icon | Locate the furnace's connector |
| Hover a row | What's cooking, the fuel, finished items waiting, and why it's stuck if it is |
| Type | Filter the list by name |

## Rules screen

| Input | Action |
|---|---|
| Click an empty filter slot holding an item | Add that item as a filter |
| Click an empty filter slot empty-handed | Pick from every item in the game (type to search, Shift + click to pick several) |
| Shift + click an item in your inventory | Add it as a filter (the item stays put) |
| Click a filter | List everything it can be (the item, exactly that item if it has enchantments, damage or a name, its tags, its mod, its categories) and click one to switch |
| Right-click a filter | Remove it |
| Type in the box + Enter | Add `#tag`, `@mod`, `%category`, a name pattern like `*slab*` or an item id. Right-click the box to clear it. |
| **Category** button | Pick a category from a list |
| Role button | Cycle General → Filtered → Overflow → Manual (Shift: backwards) |
| Whitelist / Blacklist button | Switch mode (Filtered only) |
| Checkboxes | **Only items it already holds**, **Exclude from Sort All**, **Keep sorted** (see [Filters and Routing](Filters-and-Routing.md)) |
| Click the name | Rename (Enter saves) |
| Mouse wheel / drag scrollbar | Scroll the filters once there are more than 4 rows |
| Tabs on the left (Lazy Chest only) | Back to the chest's items |
