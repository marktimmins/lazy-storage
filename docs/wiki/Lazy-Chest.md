# Lazy Chest

An upgradeable chest you can label, colour and sort, and that works with automation.

## Getting one

| How | Details |
|---|---|
| Craft | Chest surrounded by iron nuggets (edges) and redstone dust (corners). See [Recipes](Recipes.md). |
| Convert | **Sneak + right-click** a placed vanilla chest with a **Chest Upgrade Kit**. Contents are kept. A vanilla **double chest needs 2 kits** and becomes two separate Lazy Chests, each keeping its half's items. |

### Why no double Lazy Chests?

A double chest only adds 3 rows. A single Lazy Chest grows to 27 rows with ender pearls, so two Lazy Chests side
by side stay separate and each one can be upgraded fully.

## In-world interactions

**Sneak + right-click** applies the item you're holding. A **plain right-click always just opens the chest**,
whatever you're holding, so pearls, dyes and name tags are never used up by accident.

| Hold | Sneak + right-click does | Item used up? |
|---|---|---|
| Ender pearl | +1 row (9 slots), up to 243 slots (27 rows) | Yes |
| Any dye | Colours the chest | Yes |
| Sponge | Removes the colour | No |
| Named name tag | Labels the chest | Yes |

The Linking Wand is the exception: it links or unlinks the chest with a plain right-click too.

**Modded dyes** work if the mod tags them with the common `c:dyes/<colour>` tags, which most mods do.
The front face stays undyed for now so the label stays readable. This will be revisited when the chest gets
proper textures.

**Naming a name tag:** put it in an **anvil**, type a name and take it out (costs 1 level). Renaming from the
chest screen is easier and free.

## The chest screen

| Part | What it does |
|---|---|
| **Title ✏️** | Click the name (or its pencil icon) to rename. Enter saves, Esc cancels, and saving an empty name removes the label. Up to 50 characters. |
| **Sort-rule button** (Name / Mod / Count / Type) | Chooses how this chest sorts. Each chest remembers its own rule. |
| **Sort** | Sorts the chest. **Middle-click** over the chest slots does the same. |
| **Scrollbar** | Appears when the chest has more than 6 rows. Use the mouse wheel or drag it. |

The screen is only as tall as the chest needs. A 27-slot chest shows 3 rows, and the screen tops out at 6 rows,
then scrolls. Every pearl adds a full row, so there are never part-filled rows.

### Sort rules

| Rule | Order |
|---|---|
| **Name** | Alphabetical by item name |
| **Mod** | Grouped by mod, then alphabetical |
| **Count** | Largest totals first |
| **Type** | Game registry order, which roughly groups similar items like the creative inventory does |

Sorting also **compacts** the chest: partial stacks of the same item are merged.

To keep a chest sorted all the time, tick **Keep sorted** in its [rules tab](Filters-and-Routing.md). It then sorts
itself whenever its contents change.

### Shortcuts

| Input | Action |
|---|---|
| Shift + click | Move a stack between the chest and your inventory. From your inventory it goes into the whole chest, not just the rows in view. |
| **Shift + click and drag** | Move every stack you drag over. If [Mouse Tweaks](Compatibility.md#inventory-tweak-mods) is installed, it handles this instead. |
| Middle-click (over chest slots) | Sort. In creative mode, middle-clicking an item still picks it, as in vanilla. |
| Mouse wheel | Scroll |

## Breaking a Lazy Chest

- **Contents spill** on the ground, like a vanilla chest.
- The dropped chest **keeps** its slot upgrades, colour, label, sort rule and [rules](Filters-and-Routing.md)
  (role, filters, priority). Its tooltip shows the slot count.

## Redstone and automation

- **Comparators** read how full the chest is, like vanilla.
- **Hoppers** insert and extract.
- **Modded pipes and conveyors** connect through the standard item APIs: NeoForge item handler capability and
  Fabric Transfer API.

## Coming later 🚧

- Stack-size upgrades (iron, gold, diamond, netherite): one slot shows 128 to 1024 items
- An item icon display on the chest front
