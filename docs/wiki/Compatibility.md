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
always take them out one at a time, and pipes can put them back into the stack, the same on both loaders. **Mods that make tools or armour
stackable** work too: once an item stacks by itself, Lazy Storage treats it like any other stackable item and uses
the mod's stack size.

## Recipe viewers

**JEI and REI** are supported on both loaders, and **EMI** on Minecraft 1.21.1 (it has no newer build):

- The **+** button on a crafting recipe fills the terminal's [crafting grid](Storage-Network.md#crafting) from your
  storage (Shift + click for as many as possible). If something is missing, the button says so.
- The show-recipe and show-uses keys (usually **R** and **U**) work on items in the terminal grid.
- Recipes the viewer makes up for display (some special recipes) can't be filled automatically.

## Jade and WTHIT

Looking at a Lazy Storage block with **Jade** or **WTHIT** installed shows extra lines, on both loaders:

![Jade's tooltip for a Lazy Chest: slots, upgrade, role, link and contents](images/block-info.png)

| Block | Shows |
|---|---|
| Lazy Chest | Slots used / total, stack upgrade, role (filters, locked), whether it's linked |
| Storage Connector | Role, whether it's linked |
| Storage Controller | Number of linked storages, link range |

Jade can switch the lines off in its plugin settings. On Minecraft 26.4.1, WTHIT has no NeoForge build yet (Jade works on both
loaders).

## Inventory-tweak mods

- **Mouse Tweaks:** supported. Lazy Chest screens have shift + drag built in. When Mouse Tweaks is installed,
  Lazy Storage switches its own version off so the two never both act. Mouse Tweaks' scroll-wheel item moving is
  turned off in Lazy Chest screens, where the mouse wheel scrolls the chest (it works as usual everywhere else).
- **Inventory sorting mods** (e.g. Inventory Profiles Next, Quark): their sort and "move all" buttons expect vanilla
  slots, so on a Lazy Chest screen (whose slots hold up to 1,024 and scroll) they may only partly work. Nothing is
  lost: the server checks every move. Use Lazy Storage's own **Sort** there. If one of them also sorts on
  middle-click, bind **Sort Lazy Chest** (Options → Controls → Key Binds → Lazy Storage) to another key.

## Modded storage

Other mods' chests, barrels, drawers, crates and so on join the storage network through the **Storage Connector**
(see [Storage Network](Storage-Network.md#other-storage-the-storage-connector)). It uses the standard item APIs
(NeoForge item handler capability / Fabric Transfer API), so any storage that hoppers and pipes can use works,
with no per-mod code.

Things to know:

- **Shared inventories count twice.** Two connectors on blocks that are really one inventory (a multiblock vault, a
  drawer controller and its drawers, an ender-chest-style shared inventory, another storage network's interface)
  show those items twice and are treated as two storages. Connect one block per inventory. Vanilla double chests
  are recognised and counted once.
- **Void and trash inventories** (trash cans, drawers with a void upgrade) accept everything and delete it. Don't
  give a connector on one a filter or priority that sends items there.
- **Connectors read across claim borders**, like hoppers and pipes do. See [Server Admins](Server-Admins.md).

**Modpack makers:** add blocks to the block tag `lazystorage:connector_blacklist` to stop connectors attaching to
them, for example another storage mod's network interface:

```json
// data/lazystorage/tags/block/connector_blacklist.json
{ "values": ["examplemod:network_interface", "#examplemod:storage_interfaces"] }
```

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
- **Modded furnaces** built on vanilla's furnace block entity become Smelters too. Lazy Storage assumes vanilla's
  layout (input, fuel, result slots) and recipe type (blast furnace: blasting, smoker: smoking, anything else:
  smelting). A modded furnace with its own recipes may get items it can't cook; they wait in its input (shown as
  "Can't cook this" in the Smelters tab) and are never lost. Modpacks can stop a connector treating a block as a
  furnace with the `lazystorage:connector_blacklist` block tag (the connector then ignores it entirely).
- Besides items and tags, values can be worked out by the mod: `$smelting`, `$blasting`, `$smoking` (anything a
  furnace, blast furnace or smoker can cook, from the loaded recipes), `$cooks_into_food` (food a smoker or furnace
  turns into food), `$fuel` and `$unstackable`. An optional `"exclude"` list takes items out again, e.g. Smeltable is
  `"values": ["#c:ores", "#c:raw_materials", "minecraft:ancient_debris", "$cooks_into_food"], "exclude":
  ["$unstackable"]`.
- A category's id is its file path, which is what `%` filters use: `%ores`, `%ingots_gems`, `%mob_drops`, `%potions`
  (Potions & Brewing), `%smeltable` and so on, as listed in [Filters and Routing](Filters-and-Routing.md#categories).
- `icon` is optional (a bookshelf if missing). `name` is optional (the file path if missing). A `translate` name
  needs that key in a resource pack on every client; a plain string works everywhere.
- A file replaces the whole category of the same path; there is no merging. An empty `values` list keeps the
  category but matches nothing. Bad entries are logged and skipped.
- Recipes (`data/lazystorage/recipe/`) and loot tables can be overridden by datapack too.
