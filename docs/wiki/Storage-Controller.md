# Storage Controller

The heart of a [storage network](Storage-Network.md): link chests to it, then use it to see, take, store and craft
with everything in all of them from one screen.

<img src="images/items/storage_controller.png" alt="Storage Controller" width="96" align="right">

| | |
|---|---|
| **ID** | `lazystorage:storage_controller` |
| **Type** | Block |
| **Stacks to** | 64 |
| **Tool** | Pickaxe (any). Without one it drops nothing. |
| **Hardness** | 3.5 |
| **Blast resistance** | 3.5 |
| **Tags** | `minecraft:mineable/pickaxe` |
| **Creative tab** | Lazy Storage |
| **Added in** | 1.0.0 |

## Using it

- **Right-click** it to open the **terminal**: every item in every linked storage, with search, sorting, views by
  category and by chest, the Chest Manager, the Smelters tab, Sort All and a crafting grid. See
  [Storage Network](Storage-Network.md).
- **Link storages** to it with a [Linking Wand](Linking-Wand.md), or by placing [Lazy Chests](Lazy-Chest.md) and
  [Storage Connectors](Storage-Connector.md) touching it (or touching something already linked). Auto-linking
  only works for the player who placed the controller; others use the wand.
- **Sneak + right-click** it with a [Range Upgrade](Range-Upgrade.md) to extend how far away storages can be.

![The controller terminal](images/terminal.png)

## Range

Linked storages must be within **64 blocks** (measured as a sphere) and in the same dimension. Range Upgrades raise
that to 128, then 256 blocks, then the whole dimension. Storages in unloaded chunks are hidden until their chunk
loads; their link isn't lost. These are the default numbers; servers can change them (see
[Configuration](Configuration.md)).

## Breaking it

- The dropped controller **keeps its Range Upgrades** (its tooltip shows the range).
- Its **links don't** carry over: re-link your storages after moving it. The storages themselves keep their rules
  and contents.
- Remembers who placed it, for [auto-linking](Server-Admins.md#permissions-and-claims).

## Recipe

![Storage Controller recipe](images/recipes/storage-controller.png)

A [Lazy Chest](Lazy-Chest.md) in the middle, surrounded by iron ingots (corners) and redstone dust (edges). Shows in the recipe book once you've held a **Lazy Chest**.
