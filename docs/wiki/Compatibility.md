# Compatibility

## Installing

- Install on **both the server and all clients**. The mod adds blocks and screens, so it isn't server-only or
  client-only.
- Fabric needs **Fabric API**.

## AutoModpack

No special setup. Put Lazy Storage in the server's mods folder and AutoModpack syncs it to clients like any other
mod.

## Modded items

Lazy Chests and the network store any item, including items with custom data (enchantments, named items, modded tools, filled
backpacks). Items are never changed by being stored or sorted. In the terminal, items that differ only by their data (e.g. a
named diamond and a plain one) are listed separately.

## Automation mods

Lazy Chests expose their inventory through:

- vanilla `Container`, for hoppers and droppers
- the NeoForge item handler capability
- the Fabric Transfer API

That covers most pipe and conveyor mods.

**Stacked tools and armour:** a Lazy Chest slot can hold 16 identical swords as one stack. Hoppers and pipes
always take them out one at a time, and pipes can put them back into the stack. **Mods that make tools or armour
stackable** work too: once an item stacks by itself, Lazy Storage treats it like any other stackable item and uses
the mod's stack size.

## Recipe viewers

**JEI, EMI and REI** are supported, on both loaders:

- The **+** button on a crafting recipe fills the terminal's [crafting grid](Storage-Network.md#crafting) from your
  storage (Shift + click for as many as possible). If something is missing, the button says so.
- The show-recipe and show-uses keys (usually **R** and **U**) work on items in the terminal grid.
- Recipes the viewer makes up for display (some special recipes) can't be filled automatically.

## Jade and WTHIT

Looking at a Lazy Storage block with **Jade** or **WTHIT** installed shows extra lines, on both loaders:

| Block | Shows |
|---|---|
| Lazy Chest | Slots used / total, stack upgrade, role (filters, priority, locked), whether it's linked |
| Storage Connector | Role, whether it's linked |
| Storage Controller | Number of linked storages, link range |

Jade can switch the lines off in its plugin settings.

## Inventory-tweak mods

- **Mouse Tweaks:** supported. Lazy Chest screens have shift + drag built in. When Mouse Tweaks is installed,
  Lazy Storage switches its own version off so the two never both act. *Still to be checked in play:* Mouse
  Tweaks' scroll-wheel item moving might take over the mouse wheel, which the chest screen uses to scroll.
- **Inventory sorting mods** (e.g. Inventory Profiles Next): may also react to middle-click. If both sort at
  once, use the **Sort** button instead, or rebind Lazy Storage's sort key (Options → Controls → Key Binds →
  Lazy Storage) to something else.

## Modded storage

Other mods' chests, barrels, drawers, crates and so on join the storage network through the **Storage Connector**
(see [Storage Network](Storage-Network.md#other-storage-the-storage-connector)). It uses the standard item APIs
(NeoForge item handler capability / Fabric Transfer API), so any storage that hoppers and pipes can use works,
with no per-mod code.

**Modpack makers:** add blocks to the block tag `lazystorage:connector_blacklist` to stop connectors attaching to
them (e.g. another storage mod's network interface, if it causes trouble).

## Categories

The [filter categories](Filters-and-Routing.md#categories) are datapack files in
`data/<namespace>/lazystorage/categories/<name>.json`:

```json
{
  "name": {"translate": "lazystorage.category.ores"},
  "icon": "minecraft:iron_ore",
  "values": ["#c:ores", "#c:raw_materials", "minecraft:ancient_debris"]
}
```

- `name` is any text component, e.g. `"name": "Magic Crystals"`.
- `values` lists item tags (`#...`) and item ids. Tags and items from mods that aren't installed are ignored.
- Add a file to make a new category, or use the same path as one of ours
  (`data/lazystorage/lazystorage/categories/ores.json`) to replace it. `/reload` picks up changes.
- Categories mostly use common `c:` tags, so most modded items are categorised without any extra files.
