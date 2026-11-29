# Filters and Routing

Tell each storage what belongs in it once, and the network puts every new item in the right place. This works for
items you store from the terminal, and for [Sort All](Storage-Network.md#sort-all), which reorganises everything
already stored.

## Opening a storage's rules

| Storage | How |
|---|---|
| Lazy Chest | Open it and click the **rules tab** (hopper icon) on the left. The tab above it returns to the items. |
| Storage Connector | Right-click it |
| Anything linked to a controller | Open the controller, go to the **Chest Manager** tab (left side), click a row |

The rules screen has the storage's **name** at the top (click to edit; empty means the default name), what it's
connected to, its role and priority, and for Filtered storages the filters. Other roles show what they do in place
of the filters.

### Auto name

The **A** button next to the name turns on **Auto name**: the storage is named after its first filter, for example
"Diamond", "Ores & Raw" or "Create". With more filters it reads "Diamond +2". On a Lazy Chest, the
[front icon](Lazy-Chest.md#front-icon) in Auto mode then shows the first filter's item too.

- It only applies to **Filtered** storages with a **whitelist** and at least one filter. Otherwise the storage keeps
  its usual name.
- While it's on, the name box is read-only. Typing a name (here or on the chest screen title) turns it off.
- The name you typed before is kept, and comes back when you turn Auto name off.
- It's off by default, and it stays on the item when you break the storage.

## Roles

| Role | Takes |
|---|---|
| **General** (default) | Items no Filtered storage asks for. A new storage starts as General, so a network without rules stores anything anywhere. |
| **Filtered** | Only items its filters allow |
| **Overflow** | Items that *do* have a Filtered storage, when all of those are full. Unwanted items skip it. Put a comparator on an Overflow chest and wire up a lamp: when it lights up, your storage needs attention. |
| **Manual** | Nothing. The network never puts items in it. You can still take its contents out through the terminal. |

Click the role button to change it: General → Filtered → Overflow → Manual (Shift + click goes backwards). Filters only show for **Filtered** storages. If
you switch a Filtered storage to another role, its filters are kept (but ignored) and come back when you switch it
to Filtered again.

## Filters

![The rules editor: a Filtered chest with item, exact, tag and category filters](images/rules-editor.png)

A storage can have as many filters as you like. The grid always keeps a free slot (marked **+**): it grows a row at
a time, and scrolls once it has more than 4 rows. Each filter is:

| Filter | Example | Matches |
|---|---|---|
| Item | Diamond | That item (enchantments, damage and names don't matter) |
| Exact item | Exactly: Enchanted Book (Mending) | Only that item with the same enchantments, damage, name and other details |
| Tag | `#c:ores` | Every item with the tag, including modded ones |
| Mod | `@create` | Every item from that mod |
| Category | Ores & Raw | A ready-made group, see below |

**Adding filters**
- Click an empty slot with an item on your cursor, or Shift + click an item in your inventory. The item stays
  where it is; only the filter is added.
- Click an empty slot with nothing on your cursor to **pick from every item** in the game, even ones you don't
  have. Type to search. Shift + click to pick several at once.

  ![Picking a filter from every item in the game](images/rules-item-picker.png)

- Type in the box above the grid and press **Enter**: `#c:ores`, `@create`, `%ores` or `diamond`. A typo turns the
  text red.
- Click **Category** to pick a category from a list.

**Changing filters**
- **Click** a filter that was made from an item to switch it to that item's tags, its mod or its categories, and
  back. For example: Raw Iron → `#c:raw_materials` → ... → Minecraft → Ores & Raw → Raw Iron. Tags are tinted blue,
  mods purple, categories green.
- If the item had enchantments, damage or a name (an enchanted book, a renamed sword), the first click switches it
  to an **exact** filter (tinted gold): only items with the same details match. Hover it to see them. Exact filters
  can only be made from a real item (cursor or Shift + click), not typed or picked from the list.
- **Right-click** a filter to remove it.

**Whitelist / Blacklist** (the button next to the role): a whitelist takes only matching items. A blacklist takes *everything except* matching
items.

**Only items it already holds:** the storage only takes item types it already has. Handy for a hand-sorted chest
that should top up but never collect new things. This works for any role.

**Exclude from Sort All:** [Sort All](Storage-Network.md#sort-all) leaves this storage alone. Nothing is taken out,
put in or sorted. Items you store through the terminal still follow its rules. Manual storages are always left
alone, so they don't show this option.

**Keep sorted** (Lazy Chests only): the chest sorts itself by its [sort rule](Lazy-Chest.md#sort-rules) every time
items are added or removed, whether by you, a hopper or the network. It works for every role, Manual included, and
even when the chest is excluded from Sort All. Connected inventories can't sort themselves, so the box is greyed out
for them.

## Priority

Higher priority fills first. Use **-** and **+** (Shift: by 10). The default is 0, and negative numbers work too. Manual storages have no priority (or "only items it already holds"), since they never receive items.

Or **drag** storages into order in the [Chest Manager](#chest-manager): the top one gets the highest priority.

## Where an item goes

When you store an item, the network tries storages in this order:

1. **Filtered storages that want it.** The most specific filter wins: an exact item beats an item, an item beats a
   tag, a tag beats a mod, a mod beats a category, and a blacklist comes last. So a "Diamonds" chest fills before a "Gems" chest,
   even if the Gems chest has a higher priority. Equally specific storages fill by priority.
2. **Overflow storages**, if step 1 found a storage that wants the item but it's full.
3. **General storages.**

Ties are broken by priority, then storages that already hold the item, then Lazy Chests before connected
inventories. Inside a storage, items stack onto existing stacks before using empty slots.

If nothing takes an item, it stays on your cursor or in your inventory, and you're told there's no room.

## Chest Manager

![The Chest Manager listing every linked storage](images/chest-manager.png)

In the controller terminal, click the **Chest Manager tab** (book and quill, the bottom tab on the left). Every linked storage is listed with its
name, role, number of filters, priority, and for Lazy Chests how many slots are used. Filtered storages are listed
first, in about the order items reach them.

- **Click a row** to edit that storage's rules. **Back** returns to the Chest Manager.
- **Drag a row** up or down to change its priority. Rows move within their role (Filtered, Overflow, General,
  Manual); when you let go, that role's storages are renumbered so the top one has the highest priority (for three
  storages: 2, 1, 0). Specificity still comes first for Filtered storages. Dragging is off while the search box has
  text, and for storages that aren't loaded.
- **Click the sort icon** (three bars) on a Lazy Chest's row to **sort** that chest by its own sort rule, without
  walking to it. Its items stay in that chest; to move items between chests, use **Sort All**.
- **Click the target icon** on the right of a row to **locate** it: the terminal closes, the storage is
  highlighted through walls for 10 seconds, and chat tells you where it is and how far away.

  ![A located storage outlined through the wall, with its position in chat](images/locate.png)

- The search box filters the list by name.
- Storages in unloaded chunks show as "Not loaded". You can't edit them until you're close enough.

The other tabs return to the items: All Items, [By Category or By Chest](Storage-Network.md#tabs).

## Categories

| Category | Type it as | For example |
|---|---|---|
| Ores & Raw | `%ores` | Ores, raw iron, ancient debris |
| Ingots & Gems | `%ingots_gems` | Ingots, gems, nuggets, dusts, storage blocks, coal |
| Wood | `%wood` | Logs, planks, wooden slabs, stairs, doors, sticks |
| Stone | `%stone` | Stone, cobblestone, sand, gravel, dirt, clay, flint |
| Building Blocks | `%building` | Slabs, stairs, walls, glass, wool, terracotta, concrete, bricks |
| Plants & Seeds | `%plants` | Saplings, flowers, leaves, seeds, crops, mushrooms |
| Food | `%food` | Anything edible |
| Mob Drops | `%mob_drops` | Bones, string, gunpowder, ender pearls, slime, leather, feathers |
| Redstone | `%redstone` | Redstone, repeaters, pistons, hoppers, rails |
| Tools | `%tools` | Pickaxes, axes, shovels, hoes, shears, buckets |
| Weapons | `%weapons` | Swords, bows, crossbows, tridents, maces, arrows, shields |
| Armour | `%armour` | All armour, elytra, horse armour, trim templates |
| Enchanting & Potions | `%magic` | Potions, enchanted books, brewing ingredients |
| Nether | `%nether` | Netherrack, nether wood, quartz, glowstone, basalt |
| End | `%end` | End stone, purpur, chorus, shulker boxes |

Categories use the common `c:` tags too, so modded items fall into them automatically. An item can be in more
than one category.

**Modpack makers:** categories are datapack files, see [Compatibility](Compatibility.md#categories).

## Breaking a storage

Lazy Chests and Storage Connectors **keep their rules and name** on the dropped item. They need re-linking after
being placed again.
