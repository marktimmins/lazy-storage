# Diamond Stack Upgrade

Makes every slot of a [Lazy Chest](Lazy-Chest.md) hold **8 times** as much.

<img src="images/items/diamond_stack_upgrade.png" alt="Diamond Stack Upgrade" width="96" align="right">

| | |
|---|---|
| **ID** | `lazystorage:diamond_stack_upgrade` |
| **Type** | Item |
| **Stacks to** | 64 |
| **Used up** | Yes |
| **Multiplier** | x8 |
| **Creative tab** | Lazy Storage |
| **Added in** | 1.0.0 |

## Recipe

![Diamond Stack Upgrade recipe](images/recipes/diamond-stack-upgrade.png)

The **Gold Stack Upgrade** in the middle, diamonds on the edges and redstone dust in the corners. Shows in the recipe book once you've held a **Gold Stack Upgrade**.

## Using it

**Sneak + right-click** a Lazy Chest with it. Each slot of that chest then holds:

| Items that stack to 64 | Ender pearls, eggs (stack to 16) | Tools, armour (don't stack) |
|---|---|---|
| 512 | 128 | 128 |

The chest's corner brackets turn diamond coloured so you can see its tier:

![Lazy Chests with each stack upgrade tier, from wood to netherite corners](images/chest-upgrades.png)

## Good to know

- Only an **upgrade to a higher tier** is accepted; the same or a lower tier is refused.
- Applying a higher tier **replaces** the chest's current one, which is used up (it doesn't come back out). That's why
  each tier is crafted from the one before: craft the next tier from your spare one, or go straight to the tier you
  want.
- Upgrades can't be removed again. The chest keeps its upgrade when broken and placed again.
- Nothing moves between slots when you upgrade: each slot just gets bigger.
- The multiplier is the default; servers can change it (see [Configuration](Configuration.md)), and the tooltip
  always shows the current server's numbers.
- Made from the [Gold Stack Upgrade](Gold-Stack-Upgrade.md). Upgrades into the [Netherite Stack Upgrade](Netherite-Stack-Upgrade.md).

All tiers: [Iron](Iron-Stack-Upgrade.md) (x2), [Gold](Gold-Stack-Upgrade.md) (x4),
[Diamond](Diamond-Stack-Upgrade.md) (x8), [Netherite](Netherite-Stack-Upgrade.md) (x16). See also
[Bigger slots](Lazy-Chest.md#bigger-slots).
