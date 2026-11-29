<!--
Store page text for Modrinth and CurseForge (both take Markdown). Paste everything below this comment.
Images load straight from the repo (docs/wiki/images on main), so updating a screenshot there updates the store
pages too. Upload the same files to each site's gallery as well (order in docs/publishing/screenshots.md).
-->

# Lazy Storage

**Storage for people who'd rather be mining.** Upgradeable chests, one terminal to see and use everything you own,
and rules that keep it all organised by themselves.

![The controller terminal](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/terminal.png)

## Lazy Chests

- **Grow it:** sneak + right-click with an ender pearl for another row, up to 243 slots.
- **Stack it:** Stack Upgrades from Iron (x2) to Netherite (x16) put up to 1,024 items in one slot. Tools and armour
  stack 16 to a slot, even without an upgrade.
- **Find it:** dye it, label it, and show any item on its front in a little frame, or let it show what it holds.
- **Tidy it:** one click (or middle-click, or a key of your choice) sorts it. Tick *Keep sorted* and you never have to again.

![A wall of labelled Lazy Chests with front icons](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/chest-wall.png)

## One terminal for everything

Link your chests to a **Storage Controller** with the Linking Wand, and every item in every chest is in one
searchable grid.

- Search by name, `@mod` or `#tag`. Take a stack, half, or as many as fit; deposit your whole inventory, or only the
  items you already store.
- **Craft straight from storage:** the terminal has a crafting grid that fills from the network, with the vanilla
  recipe book and JEI, EMI or REI "+" buttons. It refills itself as you craft.
- **Views:** All Items, **By Category** (ores, wood, food, tools...), **By Chest**, and the **Chest Manager**, which
  lists every chest so you can edit it, sort it remotely, or **locate** it (it glows through walls).

![The By Category view](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/terminal-by-category.png)

![The Chest Manager](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/chest-manager.png)

## Rules, set once

Give each storage a role and some filters, and items go where they belong:

- **Filtered** storages take what their filters ask for: an item, **exactly** an item (same enchantments, damage and
  name), a tag, a mod, or a category like *Ores* or *Food*. More specific filters win, then priority (drag rows in
  the Chest Manager to set it).
- **General** catches everything else, **Overflow** catches what doesn't fit, **Manual** is left alone.
- **Sort All** reorganises the whole network by your rules, spread over a few ticks so the server doesn't notice.
- **Auto name** names a chest after its filter ("Diamond", "Ores & Raw"), and its front shows the matching item.

![The rules editor](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/rules-editor.png)

## Works with your other mods

- **Storage Connector:** put one on a barrel, a drawer or another mod's chest and it joins the network.
- **JEI, EMI, REI** recipe transfer, **Jade** and **WTHIT** tooltips.
- Modded items are sorted into categories through common tags, and categories are datapack files you can extend.

![A Storage Connector on a barrel](https://raw.githubusercontent.com/marktimmins/lazy-storage/main/docs/wiki/images/connector.png)

## Details

- Minecraft **1.21.1**, **NeoForge** and **Fabric** (needs Fabric API; Mod Menu optional for the settings screen).
- Needed on **both the server and the client**.
- Server owners can change the link range, chest size and stack multipliers in `config/lazystorage-server.json` or the
  settings screen. Changing them later never deletes items.
- Full player guide: the [wiki](https://github.com/marktimmins/lazy-storage/wiki).
- MIT licence. Source and issues: [GitHub](https://github.com/marktimmins/lazy-storage) ([report an issue](https://github.com/marktimmins/lazy-storage/issues)).
