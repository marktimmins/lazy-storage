# Changelog

Every push that changes the mod is released automatically with the next patch version (1.1.1, 1.1.2...), and its
release notes list its commits. Versions end in their Minecraft version (1.1.0+26.3, 1.1.0+1.21.1): `main` is the
newest Minecraft, older ones have their own branch, and the same MAJOR.MINOR means the same features.
Bigger releases (a new MAJOR or MINOR, like 1.1.0) get a written section here, which becomes that version's notes on GitHub, Modrinth and CurseForge (see `.github/workflows/release.yml`).

## 1.1.0

Now for **Minecraft 26.3** too (NeoForge and Fabric, Java 25). 1.21.1 keeps getting updates.

- **Smelters only fuel when needed:** a connected furnace gets one piece of fuel just as it's about to need it, instead
  of always keeping a spare in the fuel slot.
- **Terminal search finds enchantments:** type `mending` to see everything with Mending, books included. `$text`
  searches the whole tooltip (descriptions, lore, effects), and `-word` leaves things out (also `-@mod`, `-#tag`).
- **Terminal clicks work like a chest:** left-click picks up a full stack, right-click half, Shift a stack into your
  inventory, Ctrl one item into your inventory, Ctrl + Shift as many as fit. Holding an item, left-click stores it all.
- **Front icon on the rules tab:** the chest's front icon slot stays under the tabs when you switch to its rules, and it now looks like a little chest front in your chest's colours.
- **Switching tabs keeps your cursor where it is:** a chest's items and rules tabs (and the terminal's rules editor)
  no longer snap the mouse to the middle of the screen.
- **Worlds from 1.21.1 upgrade cleanly on 26.3:** chest contents, labels, front icons and filters follow vanilla's
  item changes (an old `chain` filter becomes `iron_chain`).
- **On 26.3:** EMI isn't supported (it has no 26.3 build); JEI and REI are. The terminal has its own recipe book.
- Version numbers now end in the Minecraft version: 1.1.0+26.3, 1.1.0+1.21.1.
- **Minecraft 26.4.1** (1.1.0+26.4.1): the same features, plus the Chest Manager fix from 1.1.1+26.3 (clicking a
  row opens that chest's rules again). NeoForge (beta builds for now) and Fabric. Needs 26.4.1, not 26.4. Worlds from
  26.3 open as they are. WTHIT on NeoForge has no 26.4 build yet; Jade, JEI and REI do.

## 1.0.0

First release, for Minecraft 1.21.1 on NeoForge and Fabric.

- **Lazy Chest:** grows with ender pearls (up to 243 slots), Stack Upgrades from Iron (x2) to Netherite (x16), and
  tools and armour stack 16 to a slot. Dye it, label it, and show an item on its front. Sort it with one click or
  middle-click (or a key of your choice), or let it keep itself sorted.
- **Storage Controller:** link chests with the Linking Wand (sneak-click links a whole wall at once) and use every
  one of them from one terminal: search, take, store, deposit your inventory (optionally only items you already
  store), and craft from the network with the built-in crafting grid, the recipe book, or JEI, EMI or REI.
- **Views:** All Items, By Category, By Chest, and the Chest Manager (edit rules, drag to set priority, sort or locate
  any chest).
- **Routing:** Filtered, General, Overflow and Manual storages, with item, exact-item, tag, mod, name-pattern
  (`*slab*`) and category filters, priorities, and an auto name from the first filter. **Sort All** reorganises the whole network by your rules.
- **Storage Connector:** brings other mods' storage (barrels, drawers, modded chests) into the network. On a
  furnace, blast furnace or smoker it becomes a **Smelter**: the network feeds it what its filters ask for, keeps it
  fuelled (one spare piece of fuel at a time) and collects the results, in full batches so a single ore never burns a whole piece of coal, with an
  optional "keep in stock" limit.
- Jade and WTHIT tooltips, a settings screen, and a server config for range, chest size and stack sizes.
- Built for servers: claim-mod friendly (auto-linking only for the controller's owner), limits on what clients can
  send, and large networks synced in parts so nobody gets disconnected. See the wiki's Server Admins page.
