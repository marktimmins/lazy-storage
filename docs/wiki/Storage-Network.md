# Storage Network 🚧

> Not in the mod yet. This page summarises the plan so players and testers know where the mod is heading.
> The full design is in [SPEC.md](../../SPEC.md).

## The idea

Place a **Storage Controller**, then link chests to it with a **Linking Wand**. The controller shows every item
in every linked chest in one merged, searchable list. You can take items out and put items in from there, and
they go to the right chest automatically.

## Planned pieces

| Block / item | Purpose |
|---|---|
| Storage Controller | The terminal. Opens the merged item view. |
| Linking Wand | Right-click the controller, then right-click chests to link them (wireless, configurable range) |
| Range Upgrade | Increases link range |
| Storage Connector | Placed facing any other mod's storage (barrels, drawers, modded chests) to add it to the network |
| Crafting Upgrade | Adds a 3x3 crafting grid that fills recipes from your storage |

## Where items go (routing)

Each chest can have a **role**:

| Role | Receives |
|---|---|
| Filtered | Only items matching its filters (exact item, tag such as `#c:ores`, mod, or category) |
| General | Items no filtered chest asks for |
| Overflow | Items whose filtered chests are full. Put a comparator on it to know when you need more storage. |
| Manual | Nothing automatically |

More specific filters win: a "Diamonds" chest beats a "Minerals" chest. After that, **priority** decides.

## Sort All

One button reorganises the whole network to match your rules. Items move to their best chest, overflow drains
back once space frees up, and each chest is sorted by its own rule.
