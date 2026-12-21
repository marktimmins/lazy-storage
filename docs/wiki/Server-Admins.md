# Server Admins

Everything a server owner or modpack maker should know before running Lazy Storage on a server.

## Installing

- Put the same Lazy Storage jar in the **server's** and **every player's** `mods` folder. A player without it can't
  join.
- **Minecraft 26.4.1:** NeoForge 26.4.1.4-beta or newer, or Fabric Loader 0.20.1 or newer with **Fabric API** 0.170.0 or newer. Java 25.
- **Minecraft 26.3:** NeoForge 26.3.0.119 or newer, or Fabric Loader 0.20.1 or newer with **Fabric API** 0.169.0 or newer. Java 25.
- **Minecraft 1.21.1:** NeoForge 21.1.80 or newer, or Fabric Loader 0.16.9 or newer with **Fabric API** 0.109.0 or newer. Java 21.
- On Fabric, Fabric API goes on the server and every client.
- Optional, client-side only: JEI or REI (and EMI on 1.21.1) (recipe transfer), Jade or WTHIT (block tooltips), and on Fabric Mod
  Menu (opens the settings screen).

## Moving a world to a newer Minecraft

A world from Minecraft 1.21.1 can be opened on 26.3 or 26.4.1 with that version of Lazy Storage, and a 26.3 world on 26.4.1. Chest contents, labels,
front icons, filters and links come along, and stored items are upgraded like vanilla's own (renamed items,
enchantments, names). As with any upgrade, back the world up first.

## Settings

The balance settings (link range, chest size, stack multipliers, Sort All speed) are in
`config/lazystorage-server.json`; see [Configuration](Configuration.md).

- The file is read when the server starts. Edit it, then restart.
- Players get the server's values when they join, so their tooltips show your numbers.
- Out-of-range values are clamped. A file that can't be read at all (broken JSON) is **replaced with the defaults**,
  so keep a copy of your edits.
- Any negative range means "the whole dimension".
- Changing stack settings repacks chests as they load, and a chest that no longer fits its items grows. Nothing is
  ever deleted.

## Permissions and claims

Lazy Storage has no access control of its own in this version: like vanilla chests, anyone who can open a block can
use it. Protection comes from claim mods (FTB Chunks, Open Parties and Claims and the like), which stop players
right-clicking blocks in claims they aren't trusted in. With that in mind:

- **Opening a controller gives access to its whole network.** Anyone who can open the controller can take from
  every linked chest, edit any linked storage's rules from the Chest Manager, and see storage positions with Locate.
  Put the controller where only trusted players can reach it.
- **Linking** with the Linking Wand needs right-clicks on both the controller and the chest, so claims protect it.
- **Auto-linking** (placing a storage next to a network) only works for the player who placed the controller.
  Everyone else uses the wand. This stops someone outside a claim joining a chest to a network inside it.
  Controllers placed in early test builds have no recorded owner and auto-link for everyone.
- **Wall-linking** (sneak + right-click with the wand) links every storage touching the clicked one. It only
  spreads through storages placed by the clicking player or by whoever placed the clicked storage (or with no
  recorded placer), and never takes a storage that belongs to another controller unless the clicking player placed
  it. Storages placed before placers were recorded have none, so they can join a wall; they still can't be taken
  from another player's network unless you placed them.
- Sneak + right-click actions on a Lazy Chest (dye, pearls, upgrades, name tags) run after other mods' checks, so a
  claim mod that blocks the click blocks them too. Adventure mode and spawn protection are respected.
- **Storage Connectors** read the inventory they face even across a claim border, the same as hoppers and pipes.
  Some claim mods have an option to block item transfer across claims.
- Jade and WTHIT show anyone who looks at a block how full it is and its routing role.

## Performance

- An open terminal shows its own player's changes at once, changes to linked Lazy Chests (other players, hoppers)
  within 2 ticks, and checks other connected inventories every 10 ticks. The scan of the network is shared by
  everyone viewing the same controller.
- Terminal actions from each player are limited per tick, so a modified client can't flood the server.
- Smelters (connectors on furnaces) are serviced once a second per controller: each can collect its output, take
  a batch to cook and add one piece of fuel when it is about to run out. What the network holds is looked up in the controller's shared contents (rebuilt
  at most every 10 ticks), so a furnace waiting for coal the network doesn't have costs almost nothing.
- Open terminals refresh the Chest Manager, Smelters and section lists every 10 ticks; only the item grid
  refreshes faster when linked chests change.
- Rules editor actions, like terminal actions, are limited per tick per player.
- Sort All works for at most `sortAllMillisPerTick` (3 ms by default) per tick. It counts each storage's contents
  once and keeps the counts up to date as it moves items, so a network that's already sorted finishes in a few ticks
  (a test network of 12 chests and 27,000 items: about 10 ms of work in total). It pauses if the controller's chunk
  unloads, and nothing is lost if it stops.
- Big networks still cost more than small ones: hundreds of large upgraded chests make terminals, Sort All and
  hopper-fed "Keep sorted" chests heavier. If your server is busy, keep `maxPearls` and the stack multipliers
  moderate.

## Chunk loading

Lazy Storage never force-loads chunks. Storages in unloaded chunks drop out of the network (shown as "Not loaded"
in the Chest Manager) and come back when their chunk loads. The Linking Wand needs the controller's chunk loaded to
link. With a whole-dimension range, linking a far-away chest therefore needs the controller's chunk kept loaded
(by a player or a chunk-loader mod).

## Removing the mod

**Empty Lazy Chests before removing the mod.** When Lazy Storage is removed, its blocks disappear from the world
together with everything inside them. Chests converted with a Chest Upgrade Kit don't turn back into vanilla
chests.
