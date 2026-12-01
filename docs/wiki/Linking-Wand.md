# Linking Wand

Links [Lazy Chests](Lazy-Chest.md) and [Storage Connectors](Storage-Connector.md) to a
[Storage Controller](Storage-Controller.md), and shows what's linked.

<img src="images/items/linking_wand.png" alt="Linking Wand" width="96" align="right">

| | |
|---|---|
| **ID** | `lazystorage:linking_wand` |
| **Type** | Item |
| **Stacks to** | 1 |
| **Used up** | No |
| **Creative tab** | Lazy Storage |
| **Added in** | 1.0.0 |

## Using it

| Input | Action |
|---|---|
| Right-click a Storage Controller | Select it (the wand glows). Sneaking works too. |
| Right-click a Lazy Chest or Storage Connector | Link it to the selected controller, or unlink it if it's already linked |
| Sneak + right-click a Lazy Chest or Storage Connector | Link it **and every storage touching it** (a whole wall, up to 256), or unlink them all if they were all linked already |
| Sneak + right-click the air | Clear the wand |
| Hold it | Outline the selected controller (gold) and everything linked to it (cyan), through walls |

![Holding the wand: the controller outlined in gold, linked storages in cyan](images/linking-wand.png)

![One sneak + right-click linked a wall of 8 chests: all outlined, "Linked 8 touching storages"](images/wand-wall-link.png)

## Good to know

- The storage must be within the controller's [range](Storage-Controller.md#range) and in the same dimension; the
  wand tells you if it's too far.
- A storage belongs to one controller at a time: linking it to another moves it there.
- **Linking a whole wall:** sneak + right-click spreads through Lazy Chests and Connectors that touch face to face.
  It only spreads through storages placed by you or by whoever placed the one you clicked, so it can't reach into a
  neighbour's storage next door, and it never takes a storage that's linked to another controller unless you placed
  it. (Storages placed with early test builds don't record who placed them, so it spreads
  through those too.)
- The controller's chunk must be loaded to link to it.
- Its tooltip shows which controller it has selected.

## Recipe

![Linking Wand recipe](images/recipes/linking-wand.png)

A diagonal: stick at the bottom-left, redstone dust in the middle, ender pearl at the top-right. Shows in the recipe book once you've held a **Storage Controller**.
