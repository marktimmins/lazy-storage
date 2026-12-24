# Lazy Chest

An upgradeable chest you can label, colour and sort, and that works with automation.

<img src="images/items/lazy_chest.png" alt="Lazy Chest" width="96" align="right">

| | |
|---|---|
| **ID** | `lazystorage:lazy_chest` |
| **Type** | Block |
| **Stacks to** | 64 |
| **Tool** | Axe (fastest); drops without one |
| **Hardness** | 2.5 |
| **Blast resistance** | 2.5 |
| **Tags** | `minecraft:mineable/axe` |
| **Creative tab** | Lazy Storage |
| **Added in** | 1.0.0 |

## Recipe

![Lazy Chest recipe](images/recipes/lazy-chest.png)

A **chest** in the middle, iron nuggets on the edges and redstone dust in the corners. Shows in the recipe book once
you've held a **chest**. Or convert a placed chest with a [Chest Upgrade Kit](Chest-Upgrade-Kit.md).

## Getting one

| How | Details |
|---|---|
| Craft | Chest surrounded by iron nuggets (edges) and redstone dust (corners). See [Recipe](#recipe) above. |
| Convert | **Sneak + right-click** a placed vanilla chest with a **[Chest Upgrade Kit](Chest-Upgrade-Kit.md)**. Contents are kept. A vanilla **double chest needs 2 kits** and becomes two separate Lazy Chests, each keeping its half's items. |

### Why no double Lazy Chests?

A double chest only adds 3 rows. A single Lazy Chest grows to 27 rows with ender pearls, so two Lazy Chests side
by side stay separate and each one can be upgraded fully.

## In-world interactions

**Sneak + right-click** applies the item you're holding. A **plain right-click always just opens the chest**,
whatever you're holding, so pearls, dyes and name tags are never used up by accident.

| Hold | Sneak + right-click does | Item used up? |
|---|---|---|
| Ender pearl | +1 row (9 slots), up to 243 slots (27 rows) | Yes |
| Stack Upgrade | Each slot holds more: x2 (iron), x4 (gold), x8 (diamond), x16 (netherite). A higher tier replaces a lower one; a lower or equal tier is refused. | Yes |
| Any dye | Colours the chest | Yes |
| Sponge (dry or wet) | Removes the colour | No |
| Named name tag | Labels the chest | Yes |

These are the default numbers; a server can change them (see [Configuration](Configuration.md)). Item tooltips
always show the current server's numbers.

The Linking Wand is the exception: it links or unlinks the chest with a plain right-click too.

**Modded dyes** work if the mod tags them with the common `c:dyes/<colour>` tags, which most mods do.
The whole chest is dyed; the frame, latch and corner brackets keep their own colours.

![Lazy Chests in all 16 dye colours](images/chest-colours.png)

**Naming a name tag:** put it in an **anvil**, type a name and take it out (costs 1 level). Renaming from the
chest screen is easier and free.

## The chest screen

![A large Lazy Chest screen with a Netherite upgrade](images/chest-screen.png)

| Part | What it does |
|---|---|
| **Title ✏️** | Click the name (or its pencil icon) to rename. Enter saves, Esc cancels, and saving an empty name removes the label. Up to 50 characters. |
| **Sort-rule button** (Name / Mod / Count / Type, above the top-right corner of the panel) | Chooses how this chest sorts. Each chest remembers its own rule. |
| **Sort** (bars icon, next to the sort-rule button) | Sorts the chest. **Middle-click** over the chest slots does the same (or the key you bind to "Sort Lazy Chest"). |
| **Scrollbar** | Appears when the chest has more than 6 rows. Use the mouse wheel or drag it. |
| **Front icon slot** | The slot under the tabs on the left, drawn like a little chest front (your chest's dye and corner colours), on both the items and the rules tab. Sets the item shown on the chest front; see [Front icon](#front-icon). |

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

## Bigger slots

**Tools, armour and other things that don't stack** stack anyway in a Lazy Chest: one slot holds **16 identical
copies**, even without upgrades. They must be identical in every way, including enchantments and names, and
**damaged** items never share a slot. You still take them out one at a time.

**Stack Upgrades** multiply every slot ([Iron](Iron-Stack-Upgrade.md), [Gold](Gold-Stack-Upgrade.md),
[Diamond](Diamond-Stack-Upgrade.md), [Netherite](Netherite-Stack-Upgrade.md)):

| Upgrade | Most items | Ender pearls, eggs (stack to 16) | Tools, armour (don't stack) |
|---|---|---|---|
| None | 64 | 16 | 16 |
| Iron (x2) | 128 | 32 | 32 |
| Gold (x4) | 256 | 64 | 64 |
| Diamond (x8) | 512 | 128 | 128 |
| Netherite (x16) | 1,024 | 256 | 256 |

Default multipliers; see [Configuration](Configuration.md).

The chest's **corner brackets** show its tier: wood (no upgrade), iron, gold, diamond or netherite.

![Lazy Chests with each stack upgrade tier, from wood to netherite corners](images/chest-upgrades.png)

A slot shows its total in smaller digits so it fits (e.g. 1024); hover for the exact number. One slot always holds one kind
of item. Clicking a big slot:

| Input | Action |
|---|---|
| Left-click | Take one normal stack (e.g. 64) |
| Right-click | Take half of that |
| Left-click holding items | Store all of them |
| Right-click holding items | Store one |
| Shift + click | Move as much as fits into your inventory |
| Number keys | Swap with that hotbar slot |
| Q / Ctrl + Q | Drop one / a stack |

To keep a chest sorted all the time, tick **Keep sorted** in its [rules tab](Filters-and-Routing.md). It then sorts
itself whenever its contents change.

### Shortcuts

| Input | Action |
|---|---|
| Shift + click | Move a stack between the chest and your inventory. From your inventory it goes into the whole chest, not just the rows in view. |
| **Shift + click and drag** | Move every stack you drag over. If [Mouse Tweaks](Compatibility.md#inventory-tweak-mods) is installed, it handles this instead. |
| Middle-click (over chest slots) | Sort. In creative mode, middle-clicking an item still picks it, as in vanilla. To use another key or button (for example if another inventory mod uses middle-click), bind **Sort Lazy Chest** in Options → Controls → Key Binds → **Lazy Storage**; middle-click then stops sorting. |
| Mouse wheel | Scroll |

## Breaking a Lazy Chest

- **Contents spill** on the ground, like a vanilla chest.
- Stacked tools and armour come out **one per item**, like they went in.
- The dropped chest **keeps** its slot and stack upgrades, colour, label, sort rule and [rules](Filters-and-Routing.md)
  (role, filters, priority). Its tooltip shows the slot count.

## Front icon

The chest front shows one item in a small iron frame, looking just like it does in your inventory (blocks show as a
little cube), so you can tell chests apart at a glance. The frame sits in
the middle of the front, over the latch, with the label above it. With no item to show, you just see the latch.

![A wall of labelled Lazy Chests with front icons](images/chest-wall.png)

| Mode | What the front shows | How to set it |
|---|---|---|
| **Auto** (default) | The item the chest holds the most of. Changes as the contents change; an empty chest shows nothing. With [Auto name](Filters-and-Routing.md#auto-name) on, it shows the first filter's item instead. | Right-click the icon slot (from Pinned or Off) |
| **Pinned** | Always the item you chose, even if the chest doesn't hold it | Click the icon slot holding the item (it stays in your hand; nothing is used up), or click it empty-handed and choose any item from the list |
| **Off** | Nothing | Right-click the icon slot while it's on Auto |

The item list has a search box (item name or id). Esc or a click outside it closes it.

![Choosing a front icon from the searchable item list](images/front-icon-picker.png)

The icon setting stays on the chest when you break and re-place it, like the label and upgrades.

## Redstone and automation

- **Comparators** read how full the chest is, like vanilla.
- **Hoppers** insert and extract. They take stacked tools and armour out one at a time.
- **Modded pipes and conveyors** connect through the standard item APIs: NeoForge item handler capability and
  Fabric Transfer API.
