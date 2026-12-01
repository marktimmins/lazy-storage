# Range Upgrade

Extends how far from a [Storage Controller](Storage-Controller.md) linked storages can be.

<img src="images/items/range_upgrade.png" alt="Range Upgrade" width="96" align="right">

| | |
|---|---|
| **ID** | `lazystorage:range_upgrade` |
| **Type** | Item |
| **Stacks to** | 64 |
| **Used up** | Yes |
| **Most per controller** | 3 |
| **Creative tab** | Lazy Storage |
| **Added in** | 1.0.0 |

## Using it

**Sneak + right-click** a Storage Controller with it. Used on anything else, it tells you where it goes.

| Upgrades in the controller | Link range |
|---|---|
| 0 | 64 blocks |
| 1 | 128 blocks |
| 2 | 256 blocks |
| 3 | The whole dimension |

Range is measured as a sphere around the controller, and links never cross dimensions. These are the default
numbers; servers can change them (see [Configuration](Configuration.md)), and the item's tooltip always shows the
current server's numbers.

## Good to know

- Upgrades stay in the controller when it's broken and placed again; they can't be taken back out.

## Recipe

![Range Upgrade recipe](images/recipes/range-upgrade.png)

An ender pearl in the middle, amethyst shards on the edges and redstone dust in the corners. Shows in the recipe book once you've held a **Storage Controller**.
