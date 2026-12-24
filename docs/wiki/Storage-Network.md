# Storage Network

Place a **Storage Controller**, link your Lazy Chests to it, and every item in every linked chest shows up in one
searchable screen. Take items out and put items in from there, and they go into the right chest automatically.

## Setting up

1. **Craft a [Storage Controller](Storage-Controller.md)** (a Lazy Chest surrounded by iron and redstone) and
   place it.
2. **Link chests**, either way:
   - **Auto-link:** place a Lazy Chest **touching the controller**, or **touching a chest that's already linked**.
     It joins automatically. (Only for the player who placed the controller; others use the wand.)
   - **[Linking Wand](Linking-Wand.md):** right-click the controller with the wand (the wand starts to glow), then right-click any
     Lazy Chest within range. Click a linked chest again to unlink it. **Sneak + right-click** a chest to link it
     and every chest touching it, a whole wall in one click. Sneak + right-click the air to clear the wand.
3. **Right-click the controller** to open the terminal.

### Other storage: the Storage Connector

Want a barrel, a shulker box, or another mod's chest or drawers in the network? Place a **Storage Connector**
against it (see [Storage Connector](Storage-Connector.md)). The connector faces the block you placed it on. Then link the connector like a chest (wand, or
auto-link by placing it touching the controller or a linked chest/connector).

![A Storage Connector on a barrel, with its Jade tooltip](images/connector.png)

- Works with any block that offers an inventory to other mods: vanilla barrels, chests, shulker boxes, hoppers,
  and most modded storage. No per-mod support needed.
- **Right-click a connector** to open its [rules](Filters-and-Routing.md) and see what it's attached to. A
  connector facing a Lazy Chest uses that chest's own rules.
- Two connectors on the same inventory are fine: it's only counted once. That includes one connector on each half
  of a vanilla double chest.
- If the inventory is removed, the connector stays linked and just shows nothing until something is there again.
- Among storages with the same rules, new items fill **Lazy Chests first**. A connected inventory gets new items
  when it already holds that item or the Lazy Chests are full. Set the connector to **Manual** to keep the network
  out of it completely, or give it filters.
- A connector on a **furnace, blast furnace or smoker** is a **Smelter**: the controller fuels it, feeds it what
  its filters ask for and collects the results, once a second. See
  [Smelters](Storage-Connector.md#smelters-connectors-on-furnaces).

  ![The Smelters tab](images/smelters-tab.png)

### Seeing your links

![Holding the Linking Wand: the controller outlined in gold, linked storages in cyan](images/linking-wand.png)

While you hold a Linking Wand that has a controller selected, that controller is **outlined in gold** and every
chest and connector linked to it is **outlined in cyan**, even through walls. Anything not outlined isn't linked.

### Range

Chests must be within **64 blocks** of the controller (measured as a sphere) and in the same dimension. If a chest
is in an unloaded chunk, its items are hidden until the chunk loads again; the link isn't lost.

**[Range Upgrades](Range-Upgrade.md)** extend this. Sneak + right-click the controller with one (used on any other block, it tells you
where it goes):

| Upgrades applied | Range |
|---|---|
| 0 | 64 blocks |
| 1 | 128 blocks |
| 2 | 256 blocks |
| 3 | The whole dimension |

These are the default ranges; a server can change them (see [Configuration](Configuration.md)).

The controller keeps its upgrades when broken and re-placed; its tooltip shows the range. Its links don't carry
over: chests need re-linking after moving the controller.

### One controller per chest

A chest belongs to one controller at a time. Linking it to another controller moves it there. Breaking a chest
removes it from the network.

## The terminal

![The controller terminal with a recipe in the crafting grid and the recipe book open](images/terminal.png)

At the top is the search box, then the merged item grid, then your inventory. Above the terminal's top-right
corner sit the **Name / Count / Mod** order button and **Sort All** (bars icon), like the Lazy Chest's sort buttons.
Two small buttons on the right of the "Inventory" label are **Deposit** (arrow up out of a tray) and **Only stored**
(funnel, green when on). Hover over any of them to see what it does. The crafting grid is on the right.

Every item type appears **once**, with the **total** across all linked chests. Totals up to 9,999 are shown exactly, in
smaller digits so they fit. Bigger ones are shortened: 12k is about 12,000 and 3.4M is about 3,400,000. Hover over an item to see the exact amount.

### Taking items

It works like clicking a chest slot:

| Click on an item | Result |
|---|---|
| Left-click | A full stack onto your cursor |
| Right-click | Half a stack onto your cursor |
| Shift + left-click | One full stack straight into your inventory |
| Shift + drag | One full stack of each item you pass over |
| Ctrl + left-click | One item straight into your inventory |
| Ctrl + Shift + left-click | As many as fit into your inventory |

### Storing items

| Action | Result |
|---|---|
| Left-click the grid while holding an item | Stores everything on the cursor |
| Right-click the grid while holding an item | Stores one |
| Shift + click an item in your inventory | Stores that stack |
| Shift + drag over your inventory | Stores each stack you pass over (main inventory and hotbar, not the crafting grid) |
| **Deposit** button | Stores your whole inventory **except the hotbar** |
| **Only stored** toggle (funnel icon next to Deposit) | When on (green), Deposit only stores item types the network already holds, so new finds stay with you. Remembered between sessions. |

The terminal grows with the height of your window (at least 6 rows, leaving a little room above and below), so
taller windows or a smaller GUI scale show more at once. Above its top-left corner is the **total number of items** in the network; hover it to see how
many different kinds that is.

Where new items go is set by each storage's [filters, role and priority](Filters-and-Routing.md). Without any
rules, they go into a chest that already holds that item if there's room, otherwise into the first linked chest
with space. If nothing has room, the item stays with you and the action bar says so.

### Sort All

![The Sort All button and its tooltip in the terminal](images/sort-all.png)

The **Sort All** button (the bars icon above the terminal) reorganises the whole network by its
[rules](Filters-and-Routing.md):

- Every item moves to the storage that wants it most. Diamonds sitting in a General chest move to your Diamonds
  chest, and items a Filtered chest no longer asks for move out of it.
- **Overflow drains:** once a Filtered chest has room again, its items come back out of Overflow.
- Items stack together: two half-empty chests of the same item become one.
- **Full chests swap:** if a chest is full of things that belong elsewhere while the chest those things need is full
  of items the first chest wants, the two trade places.
- Items that couldn't move get another go after the rest have moved, since that often frees the room they needed.
- Finally each Lazy Chest is sorted by its own sort rule.
- **Manual** storages, and storages with **Exclude from Sort All** ticked in their rules, are left completely alone.

Big networks are sorted over a few seconds; the button shows the progress, and you can keep using the terminal
meanwhile. When it's done, chat tells you how many items moved, how many chests it sorted, how many went to Overflow,
and how many had nowhere better to go (they stay where they were). Nothing is ever lost: an item is only taken out once its new storage has
confirmed it has room.

### Tabs

The **tabs on the left** of the terminal switch between five views:

| Tab | Icon | Shows |
|---|---|---|
| **All Items** | Chest | Every item type once, with its total (the grid described above) |
| **By Category** | Bookshelf | The same items in sections: Ores, Wood, Food, Tools and the other [categories](Filters-and-Routing.md#categories). An item that fits several categories shows in each; items that fit none are under **Other**, at the end. |
| **By Chest** | Lazy Chest | A section per linked chest or connected inventory: its name, its Lazy Chest front icon on the left (or the chest or block itself when there's no front icon) and its item count on the right. Each section shows only what's in that one storage. |
| **Chest Manager** | Book and quill | A list of every linked chest and connector, where you can edit rules, **sort** a Lazy Chest remotely and **locate** a storage (it's highlighted through walls). See [Filters and Routing](Filters-and-Routing.md#chest-manager). |
| **Smelters** | Furnace | Every [Smelter](Storage-Connector.md#smelters-connectors-on-furnaces) (connector on a furnace) with what it's doing right now: "Cooking 62%", "Idle", "Out of fuel", "Output full", "Can't cook this" or "Off", and its input and fuel. A power button switches one off or on; hover for details. |

![The By Category view](images/terminal-by-category.png)

![The By Chest view](images/terminal-by-chest.png)

In the two section views:

- **Click a section's header** to collapse or expand it. **Shift + click** a header, or use the **chevron button**
  above the terminal (left of the order button), to collapse or expand every section at once. The terminal remembers
  this until you quit the game. Sections start expanded; the [settings](Configuration.md) can make them start
  collapsed.

  ![By Category with every section collapsed](images/terminal-collapsed.png)

- Each header shows the section's item total; hover over it for the number of item types too.
- Items are taken and stored with the same clicks as in All Items, and the Name / Count / Mod button orders the items
  inside each section.
- **By Chest** works on that one chest: clicking an item takes it from **that chest only**, and clicking its section
  while holding an item (its header or an empty cell) **stores it straight into that chest**, whatever its filters,
  like putting it in by hand. An empty chest still has its section, so you can fill it from here.
- The search box filters the items, and a section whose name matches shows all of its items (so `logs` finds your
  "Logs" chest). Collapsed sections open while you search.

### Finding things

| Search | Finds |
|---|---|
| `iron` | Items with "iron" in the name |
| `mending` | Items enchanted with Mending, and Mending books (any word also matches enchantments) |
| `$fire` | Items whose tooltip mentions "fire" anywhere (descriptions, lore, potion effects) |
| `-stone` | Leave out items with "stone" in the name (also `-@mod`, `-#tag`, `-$text`) |
| `@create` | Items whose mod id contains "create" (the id, e.g. `@ae2`, not the display name) |
| `#ores` | Items with a tag containing "ores", e.g. `#c:ores` |
| `iron @minecraft` | Several words: all must match |

![Searching for "mending": the book and everything enchanted with it](images/terminal-search.png)

The search box is selected when the terminal opens, so you can start typing straight away (press **Esc** to
close). If you'd rather close the terminal with **E**, click the small **⌨** button next to the search box. It
switches to inventory-key mode (the button then shows **E**), and your choice is remembered. Right-click the search
box to clear it. Hover over it to see how many item types and chests the network has. The **Name / Count / Mod** button only changes the order in the terminal;
it doesn't move anything in your chests.

### Crafting

![JEI's + button fills the terminal's crafting grid from storage](images/terminal-crafting-jei.png)

Every terminal has a **3x3 crafting grid** in a panel on its right. It works like a crafting table, but it's
connected to your storage:

- **Fill a recipe from storage:** open the **recipe book** (the green book button under the grid; the book opens
  to the right of the grid) and click a recipe. The grid fills from the network first, then from your inventory. **Shift + click** fills as many crafts as
  possible (up to a stack of each ingredient). The book counts what's in your storage, so it shows everything you
  can craft. With **JEI or REI** (or EMI on 1.21.1) installed, their **+** button does the same.
- **Ingredients that can be several items** (any planks, any logs...) use whichever one you have the most of.
- **Keeps refilling:** when a grid slot runs out after a craft, it's topped up with the same item from the network,
  so you can keep clicking the result.
- **Shift + click the result** crafts everything the grid holds. Results go into your inventory, and into the
  network once your inventory is full. Then the grid is topped back up from storage to what it held, so another
  Shift + click makes another batch.
- Leftovers such as empty buckets and bottles go into the network.
- The **×** button next to the panel's title puts everything in the grid back into the network. Closing the
  terminal does the same: the grid isn't saved.
