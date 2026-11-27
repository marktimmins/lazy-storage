# Storage Network

Place a **Storage Controller**, link your Lazy Chests to it, and every item in every linked chest shows up in one
searchable screen. Take items out and put items in from there, and they go into the right chest automatically.

> **Status:** the core network works: controller, linking, merged view, taking and storing.
> Range Upgrades, visible links, filters, priorities and Sort All are still to come 🚧.

## Setting up

1. **Craft a Storage Controller** (a Lazy Chest surrounded by iron and redstone, see [Recipes](Recipes.md)) and
   place it.
2. **Link chests**, either way:
   - **Auto-link:** place a Lazy Chest **touching the controller**, or **touching a chest that's already linked**.
     It joins automatically.
   - **Linking Wand:** right-click the controller with the wand (the wand starts to glow), then right-click any
     Lazy Chest within range. Click a linked chest again to unlink it. Sneak + right-click the air to clear the
     wand.
3. **Right-click the controller** to open the terminal.

### Range

Chests must be within **64 blocks** of the controller (measured as a sphere) and in the same dimension. If a chest
is in an unloaded chunk, its items are hidden until the chunk loads again; the link isn't lost.
Range Upgrades 🚧 will extend this.

### One controller per chest

A chest belongs to one controller at a time. Linking it to another controller moves it there. Breaking a chest
removes it from the network.

## The terminal

At the top are the search box and a sort button, then the merged item grid, then your inventory with a
**Deposit** button.

Every item type appears **once**, with the **total** across all linked chests. Large totals are shortened: 1.2k is
about 1,200 and 3.4M is about 3,400,000. Hover over an item to see the exact amount.

### Taking items

| Click on an item | Result |
|---|---|
| Left-click | 1 onto your cursor. Click again for more, up to a full stack. |
| Right-click | Half a stack onto your cursor |
| Shift + left-click | One full stack straight into your inventory |
| Ctrl + left-click | As many as fit into your inventory |

### Storing items

| Action | Result |
|---|---|
| Left-click the grid while holding an item | Stores everything on the cursor |
| Right-click the grid while holding an item | Stores one |
| Shift + click an item in your inventory | Stores that stack |
| **Deposit** button | Stores your whole inventory **except the hotbar** |

New items go into a chest that already holds that item if there's room, otherwise into the first linked chest with
space. Filters and priorities 🚧 will give you full control over this.

### Finding things

| Search | Finds |
|---|---|
| `iron` | Items with "iron" in the name |
| `@create` | Items from the mod "create" |
| `#ores` | Items with a tag containing "ores", e.g. `#c:ores` |
| `iron @minecraft` | Several words: all must match |

The search box is selected when the terminal opens, so you can start typing straight away (press **Esc** to
close). If you'd rather close the terminal with **E**, click the small **⌨** button next to the search box. It
switches to inventory-key mode (the button then shows **E**), and your choice is remembered. Right-click the search
box to clear it. Hover over it to see how many item types and chests the network has. The **Name / Count / Mod** button only changes the order in the terminal;
it doesn't move anything in your chests.

## Coming next 🚧

| Feature | What it does |
|---|---|
| Range Upgrades | Extend link range (to the whole dimension at the top tier) |
| Visible links | Linked chests outlined while you hold the wand, and a "Locate" button |
| Storage Connector | Add other mods' storage (barrels, drawers, modded chests) to the network |
| Chest roles | **Filtered** (only matching items), **General** (items nobody asks for), **Overflow** (when filtered chests are full; put a comparator on it as a "storage needs attention" alarm), **Manual** |
| Filters & priorities | Exact item, tag (`#c:ores`), mod or category. More specific filters win: a "Diamonds" chest beats a "Minerals" chest. |
| Sort All | One button reorganises the whole network to match your rules |
| Crafting | A 3x3 grid that fills recipes from your storage |
