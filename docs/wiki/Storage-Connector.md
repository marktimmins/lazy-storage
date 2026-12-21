# Storage Connector

Brings any other inventory into a [storage network](Storage-Network.md): a barrel, a shulker box, or another mod's
chests, drawers or crates.

<img src="images/items/storage_connector.png" alt="Storage Connector" width="96" align="right">

| | |
|---|---|
| **ID** | `lazystorage:storage_connector` |
| **Type** | Block |
| **Stacks to** | 64 |
| **Tool** | Pickaxe (fastest); drops without one |
| **Hardness** | 2 |
| **Blast resistance** | 2 |
| **Tags** | `minecraft:mineable/pickaxe` |
| **Creative tab** | Lazy Storage |
| **Added in** | 1.0.0 |

## Using it

1. **Place it against the inventory**: it faces the block you placed it on (its teal stripe is the front).
2. **Link it** like a chest: with a [Linking Wand](Linking-Wand.md), or by placing it touching the
   [Storage Controller](Storage-Controller.md) or something already linked.
3. **Right-click it** to open its [rules](Filters-and-Routing.md) (role, filters, priority, name) and see what it's
   connected to.

![A Storage Connector on a barrel, with its Jade tooltip](images/connector.png)

## Smelters: connectors on furnaces

![A bank of furnaces and blast furnaces, each with a Storage Connector](images/smelter-bank.png)

A connector facing a **furnace, blast furnace or smoker** (or a modded furnace built on the vanilla one) becomes a
**Smelter** by itself. The rules editor's status line says "Smelter: Furnace". A Smelter isn't a storage: Deposit and Sort All
never put things in it, and its contents don't show in the terminal. Instead the controller runs it **once a
second**:

- **Takes items to cook** when its role is **Filtered**: whatever its filters ask for, but only items this furnace
  can actually cook (a blast furnace never takes food, a smoker never takes ores), and food only when it cooks into
  food (never into charcoal, whatever recipes a modpack adds). Give it the **Smeltable** category for "ores, raw
  metals and food", or narrower filters like Raw Iron or `#c:raw_materials`. Several Smelters with the same filters
  share the work.
- **Full batches only** (checkbox, on by default): it only takes as many as whole pieces of fuel cook, and waits
  until the network has that many. That's 8 for coal or charcoal, 12 for a blaze rod, 20 for a dried kelp block,
  and a stack for a coal block. So dropping a single ore into the network doesn't burn a whole piece of coal; it
  waits for the other 7. Untick it to cook anything straight away (up to 8 at a time). It also never starts a
  batch its output slot couldn't hold.
- **Keep in stock** (the - / + row, Off by default): stop cooking an item once the network holds that many of what
  it makes, e.g. 128 Iron Ingots. It counts what every Smelter is already cooking or holding finished, so with a
  wall of furnaces at 127 of 128, one furnace starts a batch and the rest wait. You end up at most one batch's worth over.
- **Add fuel when needed** (checkbox, on by default): when the furnace is about to run out of burn time with more
  left to cook (and room for the result), it puts in **one** piece of fuel: the first of coal, charcoal, a coal
  block, a blaze rod or a dried kelp block that the network holds. The piece goes in just as the last one ends, so
  the furnace never goes out mid-batch and no spare piece is left sitting in the slot when it's done. One piece at a
  time, so scarce coal goes to the furnaces that need it. It never chooses wood; put logs in yourself if that's what you want burned.
- **Collect smelted items** (checkbox, on by default): finished items go back into the network, to the chests that
  want them. Whatever doesn't fit stays in the furnace. An empty bucket left by a lava bucket comes out too.

| Role | What it does |
|---|---|
| **Filtered** | Takes, fuels and collects (as above) |
| **General** | Fuels and collects; you fill it yourself |
| **Manual** | Off: the network leaves the furnace alone |

There's no Overflow role for a Smelter: a furnace has nothing to overflow into.

![A smelter's rules: Filtered, the Smeltable category, Keep in stock Off, all three checkboxes ticked](images/smelter-rules.png)

- It only takes items from storages Sort All may use: never from **Manual** storages or ones with **Exclude from
  Sort All** ticked.
- Experience works as with hoppers: it stays stored in the furnace until a player next takes items out of it by
  hand (or breaks it).
- Smelters have their own **Smelters tab** in the terminal (furnace icon), not the Chest Manager: each row shows
  what it's cooking and how far along, its fuel, and a warning when it's stuck ("Out of fuel", "Output full"). Hover
  a row for the details and the reason; the power icon switches it off (Manual) and back on.

![The Smelters tab: two furnaces cooking, with their input and fuel, and two idle](images/smelters-tab.png)

![A blast furnace that ran out of coal shows "Out of fuel" in red](images/smelters-out-of-fuel.png)

## Good to know

- Works with any block that offers its inventory to hoppers and pipes (NeoForge item handler capability, Fabric
  Transfer API), so most modded storage works with no special support.
- Among storages with the same rules, new items fill [Lazy Chests](Lazy-Chest.md) first; a connected inventory gets
  new items when it already holds that item or the Lazy Chests are full. Set it to **Manual** to keep the network
  out of it entirely.
- A connector facing a Lazy Chest uses that chest's own rules. Two connectors on the same inventory (including each
  half of a vanilla double chest) count it once.
- It can't face a controller or another connector. Modpacks can block more with the block tag
  `lazystorage:connector_blacklist` (see [Compatibility](Compatibility.md#modded-storage)).
- If the inventory is removed, the connector stays linked and shows nothing until something is there again.
- Breaking it keeps its rules and name on the dropped item; it needs re-linking after placing it again.
- See [Compatibility](Compatibility.md#modded-storage) for shared, multiblock and void inventories.

## Recipe

![Storage Connector recipe](images/recipes/storage-connector.png)

The Lazy Chest pattern with a **hopper** in the middle: redstone dust in the corners, iron nuggets on the edges. Shows in the recipe book once you've held a **Storage Controller**.
