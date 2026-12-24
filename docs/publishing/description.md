<!--
Store page text for Modrinth and CurseForge (both take Markdown).
Modrinth: the Store pages workflow puts it there, with the gallery in gallery.json, when it changes on main.
CurseForge: paste everything below this comment by hand, and upload the pictures in gallery.json to its gallery.
Images load straight from the repo (docs/wiki/images on main), so a new screenshot there updates both pages.
-->

# Lazy Storage

**Storage for people who'd rather be mining.** Upgradeable chests, one terminal to see and use everything you own,
and rules that keep it all organised by themselves.

![A wall of labelled Lazy Chests with front icons](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/chest-wall.png)

## Lazy Chests

- **Grow it:** sneak + right-click with an ender pearl for another row, up to 243 slots.
- **Stack it:** Stack Upgrades from Iron (x2) to Netherite (x16) put up to 1,024 items in one slot. Tools and armour
  stack 16 to a slot, even without an upgrade.
- **Find it:** dye it, label it, and show any item on its front in a little frame, or let it show what it holds.
- **Tidy it:** one click (or middle-click, or a key of your choice) sorts it. Tick *Keep sorted* and you never have to again.

![Lazy Chests with each Stack Upgrade](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/chest-upgrades.png)

## One terminal for everything

Link your chests to a **Storage Controller** with the Linking Wand (one sneak-click links a whole wall of chests),
and every item in every chest is in one searchable grid.

![The controller terminal](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/terminal.png)

![Linking a wall of chests with one click](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/wand-wall-link.png)

- Search by name, enchantment, `@mod`, `#tag` or tooltip text. Take a stack, half, or as many as fit; deposit your whole inventory, or only the
  items you already store.
- **Craft straight from storage:** the terminal has a crafting grid that fills from the network, with the vanilla
  recipe book and JEI or REI "+" buttons (EMI too on 1.21.1). It refills itself as you craft.
- **Views:** All Items, **By Category** (ores, wood, food, tools...), **By Chest**, the **Chest Manager**, which
  lists every chest so you can edit it, sort it remotely, or **locate** it (it glows through walls), and
  **Smelters**, showing what every network-run furnace is doing.

![The By Category view](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/terminal-by-category.png)

![The Chest Manager](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/chest-manager.png)

## Rules, set once

Give each storage a role and some filters, and items go where they belong:

- **Filtered** storages take what their filters ask for: an item, **exactly** an item (same enchantments, damage and
  name), a tag, a mod, a name pattern like `*slab*`, or a category like *Ores* or *Food*. Drag rows in the Chest
  Manager to set the order they fill in.
- **General** catches everything else, **Overflow** catches what doesn't fit, **Manual** is left alone.
- **Sort All** reorganises the whole network by your rules, spread over a few ticks so the server doesn't notice.
- **Auto name** names a chest after its filter ("Diamond", "Ores & Raw"), and its front shows the matching item.

![The rules editor](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/rules-editor.png)

## Works with your other mods

- **Storage Connector:** put one on a barrel, a drawer or another mod's chest and it joins the network.
- **Smelters:** put a connector on a furnace, blast furnace or smoker and the network keeps it fed, fuelled and
  emptied: ores and raw food in, ingots and cooked food back to the right chests. Never logs into charcoal. A
  Smelters tab shows what every furnace is doing.
- **JEI** and **REI** recipe transfer (and **EMI** on 1.21.1), **Jade** and **WTHIT** tooltips.
- Modded items are sorted into categories through common tags, and categories are datapack files you can extend.

![A Storage Connector on a barrel](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/connector.png)

![A bank of furnaces run by the network](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/smelter-bank.png)

![The Smelters tab](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/smelters-tab.png)

## Details

- Minecraft **26.4.1**, **26.3** and **1.21.1**, **NeoForge** and **Fabric** (needs Fabric API; Mod Menu optional for the settings screen).
- Needed on **both the server and the client**.
- Server owners can change the link range, chest size and stack multipliers in `config/lazystorage-server.json` or the
  settings screen. Changing them later never deletes items.
- Full player guide: the [wiki](https://github.com/marktimmins/lazy-storage/wiki).
- MIT licence. Source and issues: [GitHub](https://github.com/marktimmins/lazy-storage) ([report an issue](https://github.com/marktimmins/lazy-storage/issues)).
