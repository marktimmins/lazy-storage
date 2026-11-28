# Changelog

Each `## <version>` section becomes that version's release notes on GitHub, Modrinth and CurseForge (see
`.github/workflows/release.yml`). Add a section before bumping `version` in `gradle.properties`.

## 0.1.0

First release, for Minecraft 1.21.1 on NeoForge and Fabric.

- **Lazy Chest:** grows with ender pearls (up to 243 slots), Stack Upgrades from Iron (x2) to Netherite (x16), and
  tools and armour stack 16 to a slot. Dye it, label it, and show an item on its front. Sort it with one click or
  middle-click (or a key of your choice), or let it keep itself sorted.
- **Storage Controller:** link chests with the Linking Wand and use every one of them from one terminal: search, take,
  store, deposit your inventory (optionally only items you already store), and craft from the network with the
  built-in crafting grid, the recipe book, or JEI, EMI or REI.
- **Views:** All Items, By Category, By Chest, and the Chest Manager (edit rules, drag to set priority, sort or locate
  any chest).
- **Routing:** Filtered, General, Overflow and Manual storages, with item, exact-item, tag, mod and category filters,
  priorities, and an optional auto name. **Sort All** reorganises the whole network by your rules.
- **Storage Connector:** brings other mods' storage (barrels, drawers, modded chests) into the network.
- Jade and WTHIT tooltips, a settings screen, and a server config for range, chest size and stack sizes.
- Built for servers: claim-mod friendly (auto-linking only for the controller's owner), limits on what clients can
  send, and large networks synced in parts so nobody gets disconnected. See the wiki's Server Admins page.
