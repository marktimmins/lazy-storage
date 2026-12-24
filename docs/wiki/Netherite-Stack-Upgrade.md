# Netherite Stack Upgrade

Makes every slot of a [Lazy Chest](Lazy-Chest.md) hold **16 times** as much.

<img src="images/items/netherite_stack_upgrade.png" alt="Netherite Stack Upgrade" width="96" align="right">

| | |
|---|---|
| **ID** | `lazystorage:netherite_stack_upgrade` |
| **Type** | Item |
| **Stacks to** | 64 |
| **Used up** | Yes |
| **Multiplier** | x16 |
| **Fire resistant** | Yes (survives lava and fire, like netherite) |
| **Creative tab** | Lazy Storage |
| **Added in** | 1.0.0 |

## Recipe

![Netherite Stack Upgrade recipe](images/recipes/netherite-stack-upgrade.png)

A **smithing table**: Netherite Upgrade template, the **Diamond Stack Upgrade** and a netherite ingot, like upgrading diamond gear. Shows in the recipe book once you've held a **Diamond Stack Upgrade**.

## Using it

**Sneak + right-click** a Lazy Chest with it. Each slot of that chest then holds:

| Items that stack to 64 | Ender pearls, eggs (stack to 16) | Tools, armour (don't stack) |
|---|---|---|
| 1,024 | 256 | 256 |

The chest's corner brackets turn netherite coloured so you can see its tier:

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
- Made from the [Diamond Stack Upgrade](Diamond-Stack-Upgrade.md).

All tiers: [Iron](Iron-Stack-Upgrade.md) (x2), [Gold](Gold-Stack-Upgrade.md) (x4),
[Diamond](Diamond-Stack-Upgrade.md) (x8), [Netherite](Netherite-Stack-Upgrade.md) (x16). See also
[Bigger slots](Lazy-Chest.md#bigger-slots).
