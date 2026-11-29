# Lazy Storage: Mod Spec and Plan

> Status: **v0.1.0 release spec** (M0-M8 done, M9 in progress). Sections 1-10 are the original design from the first
> interview (2026-11-27); where they differ from what was built, the **decision log (section 11) is what the mod does**.
> Anything still marked **[OPEN]** has a recommended default.
> Name: **Lazy Storage**. Mod id `lazystorage`. Licence: **MIT**.

---

## 1. Vision

A storage mod that keeps storage management as lazy as possible:

- **Cheap to start.** You can build a useful setup from vanilla-tier materials early in the game.
- **One place to see everything.** A controller shows every item across every connected chest, merged into one list.
- **Self-organising.** Chests have filters, categories and priorities. Inserts go to the right place automatically, and a "Sort All" button reorganises the whole network to match the rules.
- **Plays nicely with other mods.** Modded chests and modded items (including items with NBT or data components) work like vanilla ones.

### 1.1 How it differs from existing mods

| Mod | What it does well | Where we want to be different |
|---|---|---|
| Refined Storage / AE2 | Very powerful, with autocrafting | Expensive, complex, abstract "disk" storage. Items aren't in real chests you can open. |
| Tom's Simple Storage | Simple terminal over real chests | No upgradeable chest, no filters or priorities, no network-wide sort |
| Sophisticated Storage | Upgradeable chests | No central terminal or network-wide view |
| Storage Drawers | Bulk storage with front labels | Limited to a few item types per block; no general terminal |

**Our angle:** real, openable chests (like Tom's) + upgradeable chests (like Sophisticated) + labels and frames on the front (like Drawers) + **rule-driven, network-wide auto-sorting**. None of these mods does that last part, so it's our main selling point.

---

## 2. Platform and distribution

| Topic | Decision / recommendation |
|---|---|
| Edition | **Java only.** Bedrock add-ons are a completely different platform: JSON behaviour packs plus a JavaScript Script API, with no shared code. Supporting Bedrock would mean writing a second mod from scratch. Geyser (Bedrock clients on Java servers) can't show custom GUIs or block entities properly. **Out of scope.** Maybe revisit as a separate project later. |
| Loaders | **NeoForge + Fabric** from one codebase. Forge (Lex/MinecraftForge) is optional, depending on the target MC version. Since 1.20.2 most of the modding community has moved to NeoForge. |
| Multi-loader setup | A **MultiLoader-Template** style (common / fabric / neoforge Gradle subprojects) + a small platform-services layer. It avoids a runtime dependency on the Architectury API. About 90% of the code lives in `common`. |
| MC version | **Start on 1.21.1**, then **port up to the latest release**, and **backport to 1.20.1** later if there's demand. Why: 1.21.1 has a huge modpack userbase *and* uses the modern data-component item format, so porting up to newer versions is mostly small API churn. 1.20.1 uses NBT and the old Forge, which makes it the most expensive port, so we only do it if players ask for it. |
| Multi-version strategy | One git branch per MC version (`1.21.1`, `1.21.x-latest`...), with fixes cherry-picked between them. Version-sensitive code (item serialisation, networking, capabilities, GUI rendering) goes behind small internal interfaces, which keeps ports cheap. We could consider **Stonecutter** (multi-version in a single branch) once there are three or more versions. |
| Language | Java 21. Mojang mappings + Parchment. |
| AutoModpack | No special integration needed. AutoModpack syncs whatever jars the server has. Requirements: the mod must be installed on **both client and server** (correct `environment` / side metadata), it must not crash when the server and client configs differ, and it should be published on **Modrinth and CurseForge** so AutoModpack can resolve it by hash. We'll test it in a real AutoModpack setup before release. |
| Licence | **MIT**. |
| Forge (Lex) | Not for 1.21.1+. Only relevant if we do the 1.20.1 backport. |

---

## 3. Core concepts and blocks

### 3.1 Storage network

A **network** is a controller plus everything linked to it. **Decision: wireless linking.**

- **Linking Wand:** right-click a controller to select it, then right-click Lazy Chests or Storage Connectors to link or unlink them. Sneak-right-click air to clear the selection. A Lazy Chest placed *right next to* a controller or a linked chest can auto-link. This one is a small quality-of-life feature, **[OPEN]**, default on.
- **Range:** **configurable**. Default is 64 blocks from the controller, in the same dimension only. **Range Upgrades** in the controller extend it, e.g. 64 → 128 → 256 → whole dimension. Server config sets the base range, the max range, and whether cross-dimension is allowed (default off).
- **Visibility:** links have to be easy to see because they aren't physical. While you're holding the wand, linked chests are outlined and faint particle lines run to the controller. The Chest Manager has a "Locate" button.
- Each chest/connector belongs to **one** controller at a time. Linking it to a new one moves it.
- Link data is stored on the controller (a list of positions) and validated whenever something loads.

The network has to handle:
- Chunks being unloaded. Chests in unloaded chunks are hidden or greyed out, and we never force-load by default.
- Blocks being broken or added. The cached index updates incrementally.
- Several players viewing the same network at once.

### 3.2 Blocks and items (draft)

| Block / item | Purpose |
|---|---|
| **Storage Controller** | Core block. Opens the terminal GUI. One per network, and it holds the Range Upgrades. |
| **Crafting Terminal** | Controller variant, or an add-on block placed next to it, that adds a 3x3 crafting grid. See 4.5. **[OPEN]**: separate block vs. upgrade in the controller. Default: a craftable **Crafting Upgrade** item for the controller, which makes the GUI show the grid. |
| **Lazy Chest** | Our upgradeable chest. Links to the network natively. |
| **Storage Connector** | Placed facing any block that exposes an item inventory (a modded chest, barrel, drawer...). Linked like a Lazy Chest. Can be labelled and given filters/roles/priorities like a Lazy Chest. |
| **Linking Wand** | Links chests/connectors to a controller. See 3.1. |
| **Range Upgrade** (tiers) | Goes in the controller and extends the link range. |
| **Chest Upgrade Kit** | Use it on a placed vanilla chest to convert it into a Lazy Chest in place, keeping the contents. A double chest takes 2 kits and becomes 2 single Lazy Chests. |
| **Capacity Upgrade** | Ender pearl. Applied directly to the chest, no item crafting needed. |
| **Stack Upgrades** | Iron (x2), Gold (x4), Diamond (x8), Netherite (x16). Tiered, crafted items. |
| **Label** | Name tag or GUI rename. Renders on the chest front. See 3.3. |
| *Later (post-v1)* | Handheld Wireless Terminal, Import (hopper/pipe) routing, access control. See 9.1. |

### 3.3 Lazy Chest

**Getting one (decided):**
- **Recipe (decided):** shaped. Redstone dust in the corners, iron nuggets on the edges, vanilla chest in the centre. The Upgrade Kit uses the same shape with paper in the centre.
- **In-place conversion:** a **Chest Upgrade Kit** used on a placed vanilla chest turns it into a Lazy Chest *with its contents kept*. A vanilla double chest needs **2 kits** and becomes **two separate single Lazy Chests**. With only 1 kit, nothing happens and the player is told 2 are needed.

**Base capacity:** 27 slots, same as a single chest.

**Upgrades (applied at any time, in the world or through the GUI):**

| Upgrade | Mechanic | Notes |
|---|---|---|
| **Slots** | **+9 slots (one row) per ender pearl** | Configurable max, default 243 slots (27 + 24 pearls = 27 rows). The GUI is only as tall as the chest (3 to 6 rows) and scrolls beyond 6 rows. |
| **Stack size** | **Tiered stack upgrades:** Iron x2 → Gold x4 → Diamond x8 → Netherite x16 | Each tier is crafted from the previous one plus the material, and replaces it in the chest's upgrade slot. Only one stack upgrade is active per chest. The multiplier applies to the item's normal max (64 → 1024 at netherite; ender pearls 16 → 256). Unstackable items (tools, armour, potions) get a base of **16 identical undamaged copies per slot** even without an upgrade, multiplied like everything else (256 at netherite); damaged ones stay at 1 (decision 48). Multipliers are configurable. **Implemented as "virtual stacks"; see 3.4.** |
| **Colour** | Craft chest + dye (shapeless), or right-click the chest with a dye | Supports all 16 vanilla dyes plus anything tagged `c:dyes/*` (modded dyes). Sponge (dry or wet) resets the colour. |
| **Label** | Rename in the GUI, rename via the controller, or use a **name tag / anvil** | The name renders as text on the chest front. |
| **Front display** | An "icon slot" on the front, like an item frame | Shows one item, either auto-picked (the most common item inside) or set manually. Rendered by the block-entity renderer. Set in the chest screen's icon slot (decision 56). Optional auto name from the first filter (decision 57). |
| **Filters** | Whitelist / blacklist / category | See section 5. |
| **Sort rule** | Per-chest sort mode | See section 6. |

**Breaking a Lazy Chest (decided):** the **contents spill** like a vanilla chest. The dropped chest item **keeps** its upgrades (slot count, stack tier), colour, label, icon, filters, role and sort rule. Its network link is dropped, so the player re-links it after placing. This avoids the huge-NBT problem. Ender pearls used for capacity aren't refunded, because they're already "inside" the chest item.

**Redstone:** comparator output = fill level (vanilla-style, based on slots used vs. total, counting the stack multiplier). That's what makes the **Overflow chest alert** idea work (5.1).

**Double chests (decided):** **no double Lazy Chests.** A double chest only adds 3 rows, while pearls grow one chest to 27 rows, so adjacent Lazy Chests stay separate. (Double chests were built and playtested, then removed at your request.)

**Item storage format:** items are saved with an int slot index, because vanilla's `ContainerHelper` stores slots as a byte (max 255). Vanilla's `minecraft:container` item component is also capped at 256 slots, so it is never used for chest contents. If a save holds items beyond the current capacity (e.g. after a balance change), the chest grows to fit on load, so items are never deleted.

### 3.4 Virtual stacks (how stack upgrades work)

**Decision (2026-11-27):** the stack upgrade is about *visible space*. The player should **see** one slot holding 128, 256 or 1024 items. Behind the scenes, everything stays as normal vanilla-sized stacks.

- **Storage:** a chest with `V` visible slots and multiplier `m` really holds `V × m` ordinary `ItemStack`s, each at its normal max (≤ 64). Visible slot *i* is backed by real slots `[i·m, (i+1)·m)`.
- **One item type per visible slot:** every real slot in a group must be empty or hold the same item + components. Inserts that would mix types in a group are rejected.
- **What the player sees:** the visible slot shows the item with the **summed count**, using a custom count renderer: exact in smaller digits up to 9,999 (as in the terminal).
- **Clicking a visible slot:**
  - Left-click takes up to one normal stack (64) onto the cursor, since the cursor can't hold more than that.
  - Shift-click moves as much as fits into the player's inventory.
  - Clicking with an item on the cursor deposits it into the group.
- **Why this removes most of the risk:**
  - Saving uses vanilla `ItemStack` serialisation, so the 99-count codec cap doesn't matter.
  - Hoppers, pipes and the NeoForge/Fabric transfer APIs see the real slots: normal-sized stacks, no special handling.
  - Menu sync sends the real slots, and the client aggregates them for display.
  - Removing or downgrading a stack upgrade is just "the group is smaller". Items in the real slots that no longer fit spill or are refused, depending on config. Default: the upgrade can't be removed while the extra real slots are in use.
- **Counted stacks (decision 48):** an undamaged item whose max stack size is 1 can sit in one real slot with a count of up to 16 (`LazyChestBlockEntity.getMaxStackSize(ItemStack)`), so a visible slot holds 16 x m. Everything that takes items out caps at the item's own max (vanilla `removeItem`, the NeoForge item handler, network extraction), and breaking the chest drops them singly. Damaged items stay one per real slot; items must match in every component to share a slot. Mods that make tools stackable raise the item's max stack size, and those items are then handled as ordinary stackables.
- **Space cost:** with netherite (x16), 243 visible slots = 3,888 real stacks. Fine for memory and saves. The only cost is menu sync, which is why only *changed* slots are sent (vanilla already does this).

---

## 4. Controller / terminal GUI

### 4.1 Main item view

- A grid of **unique item types**, with stacks of the same item merged and a **total count** shown: exact in smaller digits up to 9,999, then shortened (12k, 3.4M). Changed after M7 playtest (was shortened above 999).
- "Same item" means **same item + same components/NBT**. Enchanted books with different enchantments, damaged tools and named items stay separate entries. Optional toggle: group items that differ only by NBT under a single expandable parent.
- **Search bar** with prefix syntax, matching JEI/EMI conventions:
  - `@mod`: by mod name
  - `#tag`: by item tag (e.g. `#c:ores`)
  - `$tooltip`: by tooltip text
  - `-term`: excludes matches
- **Sort the view by:** name, count, mod, or recently added. Ascending or descending.
- **Search sync with JEI / REI / EMI** (optional toggle).

### 4.2 Extract interactions (as requested)

| Input | Action |
|---|---|
| Left-click | Take **1** item **onto the cursor**. Repeated clicks add 1 more each, up to a full stack on the cursor. |
| Shift + left-click | Take **one full stack** (normally 64) **straight into the player's inventory** |
| Ctrl + left-click | Take **as many as fit** in the player's inventory |
| Right-click | Take **half a stack** onto the cursor (vanilla-like). **[OPEN]**, default on. |
| Middle-click (creative) | Vanilla clone behaviour, left alone |

All modifier keys can be rebound in the controls menu (Mac users don't have a convenient Ctrl).

### 4.3 Insert interactions

- Click the grid while holding an item on the cursor → insert it into the network.
- Shift-click an item in the player's inventory → insert it.
- **"Deposit all"** button → insert the whole inventory except the hotbar (configurable). Optional "deposit only items already stored in the network" mode (decision 63).
- Insertion uses the **routing rules** (section 5).

### 4.4 Alternative views / tabs

1. **All Items** (default, merged)
2. **By Category**: grouped under headers (Ores & Minerals, Wood, Food, Tools, Redstone...). Category definitions in section 5.3. An item listed by several categories shows in each (decision 58).
3. **By Chest**: one collapsible section per chest, showing its label, colour and icon. Lets you take items from a specific chest, and store straight into it (decision 58).
4. **Chest Manager**: a list of every chest on the network, where you can:
   - rename, recolour (if it's a Lazy Chest) and set the icon
   - edit filters and categories
   - set the sort rule
   - **drag to reorder priority** (decision 62)
   - "Sort this chest" / "Sort ALL" buttons
   - "Locate" button: highlights the chest in the world through walls for a few seconds. Very lazy-friendly.

### 4.5 Crafting

**Decided: in scope for v1.** A 3x3 crafting grid in the controller GUI, enabled by a Crafting Upgrade (3.2).

- **Auto-fill from storage:**
  - **JEI / REI / EMI "+" transfer:** click "+" on a recipe and the grid fills from the network. Tag/alternative ingredients are resolved by picking whichever variant the network has most of. Shift-+ fills enough for a full stack of crafts.
  - **Vanilla recipe book** support: clicking a recipe in the vanilla recipe book also fills from the network, so it works without any recipe-viewer mod.
- **Auto-refill:** after taking the output, the grid refills from the network so you can keep crafting. Shift-click the output to craft as many as possible, pulling ingredients continuously. The results go to the player's inventory, or back into the network if the inventory is full.
- **Clear grid** button sends the grid contents back into the network.
- Remaining items (empty buckets, etc.) go back to the network.
- *Not in scope:* autocrafting, i.e. crafting intermediate ingredients automatically (AE2/RS-style). Possibly a far-future feature.

---

## 5. Routing: filters, categories, priorities

### 5.1 Per-chest rules

Each storage (Lazy Chest or Connector) has:

- **Role:**
  - `Filtered` (default when filters are set): accepts only what its filters allow.
  - `General`: catch-all for items that **no** filtered chest asks for.
  - `Overflow`: receives items that **do** have a matching filtered chest, but where all of those chests are full. Combined with comparator output (3.3), players can wire a lamp or alarm to know "my storage needs attention".
  - `None/Manual`: never receives routed items. Contents are still visible and extractable. Good for chests you want to fill by hand.
- **Mode** (for Filtered): `Whitelist` | `Blacklist`
- **Filter entries.** Each one is one of:
  - an exact item (optionally matching NBT/components)
  - an item **tag** (`#c:ores`, `#minecraft:logs`)
  - a **mod** (`@create`)
  - a **category** (section 5.3)
- **Priority:** an integer. Set it by dragging in the Chest Manager, or type it directly.
- **"Only accept items already present"** toggle. Handy for overflow-free organisation.
- **"Locked / Exclude from Sort All"** toggle, for chests the user wants left alone.

### 5.2 Insertion algorithm

When an item enters the network (through the controller, an import, or Sort All):

1. Find the **Filtered** storages whose filter accepts the item.
2. **If there are any matches** ("requested" item):
   1. Order them by **specificity first** (decided): an exact-item whitelist beats a tag, which beats a mod, which beats a category. So a "Diamonds" chest beats a "Minerals" chest.
   2. Then by **priority** (higher first).
   3. Within each chest, **stack onto existing stacks** before using empty slots.
   4. Fill in that order. Whatever doesn't fit goes to the **Overflow** chests (by priority), then to the **General** chests.
3. **If there are no matches** ("unrequested" item): it goes to the **General** chests (by priority).
4. Whatever still doesn't fit stays where it came from (the player's cursor/inventory, or the source slot during Sort All), and the player gets a "Storage full" message.

Note: blacklist-mode chests count as matches at the lowest specificity ("anything except X"), which puts them just above General.

### 5.3 Categories

Categories are **named groups of item tags + item IDs**, defined in a **datapack/config JSON**. That means modpack makers can extend them, and modded items get categorised automatically through common tags (`c:ores`, `c:ingots`, `c:foods`...).

Default categories (draft): Ores & Raw, Ingots & Gems, Building Blocks, Wood & Logs, Stone, Plants & Seeds, Food, Mob Drops, Redstone, Tools, Weapons, Armour, Enchanting & Potions, Nether, End, Misc.

Fallback for untagged items: we use the **creative tab** the item belongs to as a weak category hint.

---

## 6. Sorting

### 6.1 Sort a single chest (local)

- Triggers: **middle-click** inside the chest GUI (configurable keybind), or the **Sort button** in the GUI.
- Compacts partial stacks, then orders them by the chest's **sort rule**:
  - Name (A→Z)
  - Mod, then name
  - Category, then name
  - Count (most first)
  - Item ID / registry order ("by type")
- Compatibility: middle-click conflicts with Inventory Profiles Next, Mouse Tweaks, and creative-mode clone. We'll detect those and defer to them, and make the keybind configurable.

### 6.2 Sort a chest remotely

From the Chest Manager: "Sort" runs the same local sort on the chosen chest. Its contents stay in that chest.

### 6.3 Sort ALL (network-wide reorganisation)

This is the headline feature:

1. **Plan:** take a snapshot of every item in every non-locked storage, then work out the ideal placement using the routing rules (5.2), so each item ends up in its best-matching chest.
2. **Execute:** move items using a transactional simulate → commit approach, so **nothing is ever lost or duplicated**. If a move fails partway, the item stays where it was.
3. **Finish:** compact and run the local sort (6.1) inside each chest using that chest's own rule.
4. **Performance:** large networks are processed **over several ticks** (a budget of N slot operations per tick), with a progress bar in the GUI. The plan becomes invalid and is recomputed if a player changes contents mid-sort.
5. **Report:** "Moved 1,234 items across 18 chests. 210 went to Overflow, 37 couldn't fit anywhere and stayed in place."

Sort All uses the same Filtered → Overflow → General rules as insertion (5.2). It also **pulls items back out of Overflow** into their proper Filtered chest once that chest has room again, so Overflow drains itself when the player expands storage. Items sitting in a General chest that a Filtered chest now asks for get moved there too. Chests with the `None/Manual` role, or marked Locked, are never touched.

---

## 7. Mod compatibility

### 7.1 Modded storages

- **NeoForge:** the item handler capability (`Capabilities.ItemHandler.BLOCK`). On newer NeoForge versions this is the new transfer/resource-handler API.
- **Fabric:** the Transfer API (`Storage<ItemVariant>` via `ItemStorage.SIDED`).
- The **Storage Connector** uses these, so it works with Iron Chests, Sophisticated Storage, barrels, Storage Drawers, Create vaults, modded crates and so on, with no per-mod code.
- We'll **expose our own chests** through the same APIs so hoppers, pipes and other mods can insert into and extract from Lazy Chests.
- Blacklist via config/tag for blocks that shouldn't be connected (e.g. other storage-network controllers, which would cause recursion).

### 7.2 Modded items

- All item identity is **Item + DataComponents** (1.20.5+) or **Item + NBT** (older versions). Nothing is lost on round-trip.
- Network sync sends full stacks, so tooltips and rendering of modded items work properly.
- Edge cases we'll test: items with large NBT (backpacks, filled shulker boxes), items with max stack sizes that aren't 64 (16, 1, or modded values above 64).

### 7.3 Recipe viewers and other integrations

- JEI / REI / EMI: search sync, recipe transfer (if a crafting terminal exists), and showing what's stored.
- Jade / WTHIT: tooltips on chests showing the label, slots used/total, filter and priority.
- Inventory sorting mods: avoid conflicts (6.1).

---

## 8. Multiplayer, security and performance

- **Server-authoritative.** The client only sends intents ("extract X × n"), and the server validates them.
- **Item-list sync:** a full snapshot when the GUI opens, then **delta updates**. Packets are split up so huge networks don't exceed size limits.
- **Index caching:** the controller keeps an in-memory index (item → [storage, count]) that updates when storage changes, rather than rescanning every tick.
- **Access control:** **post-v1.** In v1 any player can use any controller, like vanilla chests. Claim mods (FTB Chunks, Open Parties and Claims) already block interaction in protected areas, and we'll make sure we respect their checks. Later: an owner lock + trusted players list, plus FTB Teams support.
- **Linking across claims:** a player can only link a chest they're allowed to open. We check this when linking.
- **Config:** server config for max slots, stack multipliers, network range, sort ops per tick, and whether to allow connecting other mods' storages.

---

## 9. Milestones

All v1 work targets **MC 1.21.1** (NeoForge + Fabric).

| # | Milestone | Contents |
|---|---|---|
| **M0** | Project skeleton | Multi-loader Gradle setup (MultiLoader-Template), git repo, CI build (GitHub Actions), dev runs for both loaders, placeholder blocks |
| **M1** | Lazy Chest | Block + BE + GUI with scrolling, slot upgrades (ender pearl), colour, label, front display, local sort + middle-click, comparator output, Chest Upgrade Kit, transfer-API exposure. **Status (2026-11-28):** done (the front item-icon display landed in M8, decision 56). Added after playtests: rename by clicking the title (marked with a pencil icon), a screen sized to the chest, shift+drag quick-move (handed to Mouse Tweaks when installed), +9 slots per pearl, shaped recipes with recipe-book unlocks, the 2-kit double chest conversion, and an int-slot save format. Covered by 9 GameTests on both loaders. |
| **M2** | Network + Controller | Linking Wand, range + Range Upgrades, link visualisation, index, terminal GUI with merged view, search, extract/insert interactions, multiplayer sync. **Split:** **M2a (done 2026-11-27):** controller + terminal (merged view, search `word`/`@mod`/`#tag`, Name/Count/Mod view order, all click actions, Deposit button), Linking Wand, 64-block range, auto-link on placement, one controller per chest, stale-link pruning, live updates (full snapshot when contents change, checked every 10 ticks). 8 network GameTests. **M2b (done 2026-11-27):** Range Upgrade item (sneak-apply on the controller, 64 → 128 → 256 → whole dimension, kept on the controller item) and through-wall outlines of the selected controller (gold) and its links (cyan) while holding the wand. Locate moves to the Chest Manager (M4); delta sync deferred until a large network needs it. |
| **M3** | Connector | Modded-storage support through capabilities / Transfer API. **Done 2026-11-27:** Storage Connector (faces an inventory, links like a chest, auto-links, status on right-click). The network works on a `NetworkStorage` abstraction (Lazy Chest, NeoForge item handler, Fabric Transfer API). Inventories are de-duplicated (both halves of a vanilla double chest count as one inventory, found in playtesting); connectors facing nothing stay linked but offline. `lazystorage:connector_blacklist` block tag. 5 connector GameTests run through each loader's real item API. |
| **M4** | Routing | Filters, roles (Filtered/General/Overflow/Manual), categories (datapack), priorities, insertion algorithm, Chest Manager tab. **Done 2026-11-27:** `StorageRules` (role, whitelist/blacklist, filters, priority, only-existing) on Lazy Chests and Connectors, kept on the item. Insertion algorithm of 5.2. 15 datapack categories. Rules editor (rules tab in the chest, right-click a connector, or from the Chest Manager), with filter cycling (item → tags → mod → categories), an item picker and a growing filter grid. Chest Manager tab in the terminal with Locate (10 s through-wall highlight plus chat coordinates). "No room" action-bar message. 14 routing GameTests. Deferred: drag-to-reorder priority, typed priority, component-exact item filters, creative-tab category fallback, "Locked / exclude from Sort All" (with M5). |
| **M5** | Sort All | Planner + transactional multi-tick executor + progress UI + overflow draining. **Done 2026-11-27:** Sort All button in the terminal (shows progress), `SortAllJob` run by the controller's ticker (decisions 37–40), overflow draining, unwanted items moved out, local sort of every Lazy Chest at the end, chat report. "Exclude from Sort All" (locked) and "Keep sorted" (decision 41) in the rules editor. The report also counts chests sorted, so a run that only sorted inside chests doesn't say "nothing to do". 9 GameTests. Not done: remote single-chest sort from the Chest Manager (6.2), moved to M8. |
| **M6** | Crafting | Crafting Upgrade, 3x3 grid, auto-refill, vanilla recipe book fill, JEI/REI/EMI recipe transfer. **Done 2026-11-27:** 3x3 grid in a side panel of every terminal (no upgrade, decision 42), vanilla recipe book, fill from network then inventory, auto-refill, shift-craft, leftovers to the network, Clear button, JEI/EMI/REI "+" transfer, R/U on terminal items and exclusion areas (decisions 42-46). 6 GameTests. |
| **M7** | Stack upgrades | Iron/Gold/Diamond/Netherite tiers using virtual stacks (3.4). **Done 2026-11-27:** four Stack Upgrade items (ring recipes, Netherite by smithing), sneak + right-click to apply (decision 49), contents re-laid per visible slot on upgrade, grouped view slots with server-side click handling (decision 50), compact counts and "Stored" tooltip, counted stacks of 16 for unstackables (decision 48), NeoForge handler and hopper extraction one at a time, Chest Manager counts visible slots. 7 GameTests. |
| **M8** | Polish and integrations | Remote single-chest sort from the Chest Manager (6.2), Jade/WTHIT, By-Category / By-Chest views, locate-chest highlight, textures/models, sounds, config screens. **Done 2026-11-28, in playtested chunks:** 1. textures (done, decision 51), 2. quick wins (done: remote sort, Jade/WTHIT, sounds; decisions 53-55), 3. chest front item display (done, decisions 56-57), 4. By-Category / By-Chest views (done, decision 58), 5. server config + config screen (done, decision 59). |
| **M9** | Release 1.0 | Modrinth + CurseForge, AutoModpack test, docs/wiki, localisation scaffold. **In progress (2026-11-28):** last features (decisions 60-64), full review and fixes (decisions 65-67), release workflow (`.github/workflows/release.yml`: publishes when the version changes on main), store page text, icon (`scripts/gen_icon.py`) and screenshot list in `docs/publishing/`. |
| **M10** | Port | Port up to the latest MC release. 1.20.1 backport on demand. |

### 9.1 Backlog (post-v1, decided as "later")

- Handheld **Wireless Terminal** (open the network from anywhere in range)
- **Import routing**: controller/import block accepts hoppers/pipes and auto-routes by the rules (an "auto-sorting input chest")
- **Access control**: owner lock, trusted players, team support
- Cross-dimension links (as a top-tier Range Upgrade)
- Autocrafting (maybe never; it's a different mod's niche)

---

## 10. Risks / technical notes

- **Stack sizes above 64:** risk is *reduced* by the virtual-stack design (3.4), since real storage stays vanilla-sized. What's left is custom GUI work: rendering aggregated counts, and click handling across slot groups.
- **Huge NBT** when chests keep their contents on break (3.3).
- **Unloaded chunks** in wireless networks (3.1).
- **Cross-mod insertion rules.** Some modded storages reject items or have dynamic capacity, so the Sort All planner must always *simulate* before it commits.
- **Middle-click conflicts** with other inventory mods.

---

## 11. Open questions log

Decisions from the interview are recorded here.

### 11.1 Decided (interview, 2026-11-27)

| # | Question | Answer |
|---|---|---|
| 1 | Bedrock support? | Out of scope. It's a separate platform with no shared code. |
| 2 | MC version | You want both latest and older. Start with whichever is easiest → **1.21.1 first**, port up to latest, backport 1.20.1 on demand. |
| 3 | How do chests connect? | **Wireless linking** with a Linking Wand |
| 4 | Link range | **Configurable**, same dimension by default, extended by Range Upgrades |
| 5 | Breaking a Lazy Chest | **Contents spill**, upgrades/colour/label/filters stay on the item |
| 6 | Stack-size upgrade item | **Tiered:** Iron x2, Gold x4, Diamond x8, Netherite x16 |
| 7 | v1 controller extras | **Crafting grid** that auto-fills recipes from connected storage. Handheld remote, hopper import and access control are deferred. |
| 8 | Left-click target | **Cursor** (1 item). Shift = stack to inventory, Ctrl = all to inventory |
| 9 | Specificity vs priority | **Specificity first**, then priority |
| 10 | Unmatched / overflow items | Unrequested items → **General** chest. Requested items whose chests are full → **Overflow** chest first, then General. Overflow is useful with comparators for "needs attention" alerts. |
| 11 | Getting a Lazy Chest | **Recipe + Chest Upgrade Kit** for in-place conversion |
| 12 | Licence | **MIT** |
| 13 | Name | **Lazy Storage** (`lazystorage`) |
| 14 | Stack upgrades internally | **Virtual stacks:** the player sees 128+ in one slot, but storage stays as normal-sized stacks (3.4) |
| 15 | Double chests | **None.** Lazy Chests are always single. A vanilla double chest takes 2 kits and becomes 2 Lazy Chests (decided after playtesting a double-chest version). |
| 16 | Docs | A player wiki in `docs/wiki/`, kept current as features land |
| 17 | Pearl size | +9 slots (one row) per pearl, max 243 |
| 18 | Shift+drag | Built in. Turns itself off when Mouse Tweaks is installed and lets that mod handle it. |
| 19 | Controller recipe | Lazy Chest centre, iron ingots in the corners, redstone on the edges (kept after playtesting) |
| 20 | Linking Wand recipe | Diagonal: stick, redstone, ender pearl |
| 21 | Auto-link (11.2 D) | **On:** a chest placed touching a controller or a linked chest joins that network |
| 22 | Routing before M4 | Inserts go to a chest already holding the item, then to the first linked chest with space (link order) |
| 23 | Terminal Deposit button | Stores the whole inventory except the hotbar |
| 24 | Applying items to chests | **Sneak + right-click** applies pearls, dyes, sponge, name tags and the Upgrade Kit. A plain right-click always opens the chest, so nothing is used by accident (playtest feedback). The Linking Wand works with either. |
| 25 | Terminal search | Selected automatically when the terminal opens ("typing mode", default). A ⌨/E toggle in the terminal switches to "inventory-key mode" (E closes, click to search). Saved in `config/lazystorage-client.json`. Hint just says "Search"; item-type and chest counts are in its tooltip. |
| 26 | Large counts | Drawn smaller only when they would overflow the slot, at a scale that keeps the font pixel-sharp at every GUI scale |
| 27 | Range Upgrade | One item type applied up to 3 times (sneak + right-click the controller). Recipe: ender pearl centre, amethyst edges, redstone corners. |
| 28 | Visible links | Through-wall box outlines while holding a wand with a controller selected; server refreshes every 10 ticks |
| 29 | Connector recipe | Lazy Chest pattern with a hopper in the centre |
| 30 | Routing with connectors (until M4, now replaced by 31–33) | Pass 1: any storage already holding the item. Pass 2 (empty space): Lazy Chests first, then connected inventories, so a connector on e.g. a furnace isn't flooded |
| 31 | Default role | **General**: a storage without rules takes anything, so a fresh network behaves as before. Adding a filter to a General storage makes it Filtered. |
| 32 | Item filters | Match the item only, ignoring components (enchantments, damage, names). Exact-component matching added as its own filter kind in decision 60. |
| 33 | Routing tie-breaks | Within a group (filtered with equal specificity, overflow, general): priority, then storages already holding the item, then Lazy Chests before connected inventories, then link order. "Only items already here" applies to every role. |
| 34 | Rules editor | One screen for Lazy Chests and Connectors: a **rules tab** on the left of the chest screen (same tab style as the terminal; replaced a funnel button after playtest), plain right-click on a connector (replaces the M3 status message), or a row in the Chest Manager. Layout top to bottom: name, status, role (+ whitelist/blacklist), priority, "only items it already holds", "exclude from Sort All", "keep sorted", then the filter section. The role button cycles **General → Filtered → Overflow → Manual** (Filtered right after the default, changed after playtest; the enum order is unchanged because ordinals go over the network). **Filters only show for Filtered storages**; other roles show a description in a recessed box instead, and keep their filters hidden for when they switch back. Priority and "only items it already holds" apply to Filtered, General and Overflow, and are hidden for Manual. Filter section: text box (`#tag`, `@mod`, `%category`, item id) and Category picker **above** the grid. Grid: click with an item to add, click an empty slot to pick from every item (creative-search order, searchable), click an entry to cycle item → tags → mod → categories, right-click to remove. **No filter cap** (1000 as a technical guard): the grid always keeps one free slot, grows a row at a time (the panel grows upwards) and scrolls past 4 rows. Shift-clicking an inventory item adds a filter only to Filtered storages. |
| 35 | Categories | Datapack JSON at `data/<ns>/lazystorage/categories/`, values are tags and item ids, 15 defaults built mostly from `c:` and vanilla tags. No "Misc" category: General storages already catch everything else. |
| 36 | Chest Manager | A tab in the controller terminal (tabs on the left). Rows sorted Filtered → Overflow → General → Manual, then priority. Click a row to edit, click the target icon to Locate. Priority is set in the rules editor; drag-to-reorder is deferred to polish. |
| 37 | Sort All planning | No precomputed plan: one item type at a time, each move recomputes the insertion order (5.2) from live contents and moves one stack from the storage holding it in the worst place (not wanted at all, then lowest rank) to the best-ranked storage with room. Moves only ever go up the order, so it always terminates, and players can keep using the network mid-sort (replaces "recompute the plan if contents change"). |
| 38 | Sort All safety | Each move simulates the insert (`NetworkStorage.simulateInsert`: Lazy Chest maths, NeoForge `simulate=true`, Fabric aborted transaction) and only extracts what the destination accepts. Anything refused anyway goes back to its source, then anywhere in the network, and only as a last resort is dropped at the controller. |
| 39 | Sort All budget | Time-based, about 3 ms per server tick (instead of N slot operations), run by the controller's block-entity ticker. Not saved: if the controller unloads mid-sort, it simply stops (everything is consistent after every move). Progress goes to open terminals by a menu data slot; the report goes to the starter's chat. |
| 40 | Sort All scope | Manual storages and storages with "Exclude from Sort All" (`StorageRules.locked`, a checkbox in the rules editor, hidden for Manual) are neither emptied, filled nor sorted. Items with nowhere better to go stay where they are and are counted in the report. |
| 41 | Keep sorted | Per-chest checkbox in the rules editor (`StorageRules.autoSort`, rides along on the item with the other rules). Any content change schedules a block tick one tick later, which sorts the chest by its own sort rule, so bursts of changes cost one sort and sorting never runs inside another container operation. Lazy Chests only (greyed out for connectors), works for every role and regardless of "exclude from Sort All". |
| 42 | Crafting availability | Every controller terminal has the crafting grid; no Crafting Upgrade item (resolves open question E). |
| 43 | Crafting layout | A raised side panel right of the terminal (past its scrollbar): title with a Clear (×) button, 3x3 grid, down arrow, big result slot, recipe-book button. The vanilla recipe book opens **right of the crafting panel**, top-aligned with it, with its category tabs in a gap that leaves the same 14 px as between terminal and panel. While open it counts as part of the screen (`imageWidth` includes it), so JEI/EMI/REI place their item list beside it. Terminal, panel and book are centred as a group (changed after playtest: the book was on the left, away from the grid, and overlapped at some resolutions). The book is placed by giving it a made-up screen size, since vanilla always positions it from the centre. On screens too narrow for all three, the book covers the screen while open (vanilla behaviour) and the terminal isn't drawn behind it. Menu slots follow vanilla's crafting table (result 0, grid 1-9, inventory 10-45) so the recipe book and recipe viewers work unchanged. |
| 44 | Crafting grid lifetime | Not saved and not shared: closing the terminal puts the grid back into the network (then the player's inventory, then the ground). Clear does the same on demand. |
| 45 | Filling recipes | Recipe book and JEI/EMI/REI "+" all send vanilla's place-recipe packet; the menu's `handlePlacement` empties the grid, lays the recipe out with vanilla's shape code and takes ingredients from the network first, then the inventory. Tag ingredients use the variant with the most stored. Shift fills as many crafts as possible, capped at a stack per ingredient. If nothing fits, the ghost recipe is shown. The book counts network contents (client copy, capped at 100k per item). Viewer recipes the server doesn't know (made-up display recipes) can't be filled. |
| 46 | Crafting after the click | After a normal click on the result, a grid slot that ran out is refilled with one of the same item from the network; leftovers (empty buckets, bottles) go into the network. **Shift-clicking the result crafts only what the grid holds** (no refill mid-click), results going to the inventory then the network; afterwards each slot is topped back up from the network to what it held before the click, so the next shift-click makes another batch (changed after playtest: it used to keep refilling and craft far more than a stack). |
| 47 | Recipe viewer builds | JEI, EMI and REI are compile-only (all optional at runtime). JEI and EMI plugins live in common (`integration/`); REI's API isn't in Mojang mappings, so its plugin lives in `common/src/rei` and each loader compiles it against its REI build. JEI is pinned to 19.21.0.247, the newest built with a Fabric Loom this project accepts (Loom 1.8). Dev clients run with the viewer in `dev_recipe_viewer` (jei, emi, rei, none). |
| 48 | Unstackables in Lazy Chests | Undamaged items with max stack 1 (tools, armour, potions) stack to 16 identical copies per visible slot without any upgrade, and stack upgrades multiply that (requested at M7 playtest planning). Stored as a **counted stack** in one real slot rather than 16 more hidden slots, to keep slot counts and speed unchanged; amends decision 14 for these items only. Extraction always hands out one at a time; damaged items never share a slot; items must be identical in every component. Mods that make tools stackable change the item's max stack size, so those items simply use the normal virtual-stack path. Counts above vanilla's codec limit (99, possible with such mods) are saved in an extra `LazyCount` field. |
| 49 | Stack upgrade items and recipes | Iron, Gold, Diamond, Netherite Stack Upgrade. Recipes: a ring of 4 material on the edges and 4 redstone in the corners around a chest (Iron) or the previous tier; Netherite at the smithing table (template + Diamond upgrade + netherite ingot). Applied with sneak + right-click on a Lazy Chest; a higher tier replaces a lower one, which is used up (no refund, since each tier contains the previous); lower or equal tiers are refused. Upgrades can't be removed. (First built with placeholder icons; drawn textures since decision 51.) |
| 50 | Clicks on visible slots | View slots show the group total as one stack (vanilla slot sync carries counts above 64). Pickup, shift-click, number-key swap and drop on view slots are handled on the server by the menu (one normal stack at a time to the cursor, half on right-click, shift-click moves all that fits, a different item swaps only if the slot's contents fit on the cursor); the client doesn't predict them and waits for the sync. Drag-distribute and double-click use vanilla logic through the slot's group-aware methods. |
| 51 | Textures | Generated in code by `scripts/gen_textures.py` (no artist; user asked for reliably generated art), 16x vanilla style. Only 16x: resource packs replace textures one by one, so high-resolution vanilla packs work alongside 16x mod textures. The Lazy Chest keeps vanilla birch planks as its dyeable body (so packs, including high-resolution ones, restyle it) with our untinted frame/bracket/latch overlay on top (cutout render layer on both loaders). Controller and connector: dark metal casing with cyan accents. Items: wand, kit, range upgrade and four tier-coloured stack upgrades with one shared shape. |
| 52 | Chest corners show the stack tier | User request. The corner brackets are their own greyscale overlay (tint index 1), tinted by a `tier` block state (0-4) mirrored from the block entity: wood (none), iron, gold, diamond, netherite. A block state, not block-entity data, so the chunk re-renders when the tier changes. Placement reads the tier from the item's `chest_upgrades`; chests upgraded before this catch up when opened. Upgrades used on the wrong block now say where they go. |
| 53 | Remote sort (6.2) | A sort icon (three bars) on each loaded Lazy Chest row in the Chest Manager, left of Locate. Runs the chest's own local sort; action-bar "Sorted X" / "X was already sorted". Rides on the existing Chest Manager packet (`EditMemberPayload` gained an action). |
| 54 | Jade / WTHIT | One shared `integration/BlockInfo` (server writes a tag, client builds lines; no overlay imports) and two thin plugins in `common/src/overlay`, compiled by each loader against its own build (like REI). Lines: chest slots used/total, stack multiplier, rules summary (shared with the Chest Manager via `RulesSummary`), linked or not; controller link count and range. Dev clients load one overlay (`dev_info_overlay`); GameTest runs load none, because the overlays message joining players and mock players can't take packets. |
| 55 | Sounds | Vanilla sounds, no custom audio: Lazy Chest open/close (barrel, slightly higher pitch, with an openers counter like a barrel), sorting a chest by hand or remotely (bundle insert; higher pitch when nothing moved), Sort All finished (soft level-up chime to the player who started it), Locate (orb pickup). Existing item-application sounds stay. |
| 56 | Front icon (3.3) | Data component `lazystorage:front_icon` with three modes: **Auto** (default: the item type with the most items inside, first in slot order on a tie, nothing when empty; the first filter's item when auto name applies, decision 57), **Pinned** (a chosen item, count 1, need not be in the chest) and **Off**. Set in a ghost slot under the chest screen's tabs: click holding an item pins it (nothing used up), click empty-handed opens the item picker shared with the rules editor (pins any item; sent as a menu button id = base + item registry id), right-click: Auto → Off, Off or Pinned → Auto. Item-frame add/remove sounds. The server works the icon out at most once per tick after a change (block tick, shared with auto-sort) and sends a block update only when it changes. Drawn flattened in an 8-pixel iron frame centred on the front (block items in their inventory view, the tilted cube, after playtest; flat items in the item-frame view), which covers the latch (moved to the middle of the front texture after playtest); the label sits above. Kept on the chest item like the label. |
| 57 | Auto name | Opt-in `auto_name` flag in `StorageRules` (so it rides along with the rules on the item and works for Connectors too). On a Filtered whitelist storage with filters, the shown name is the first filter's name (item name, tag translation or tidied path, mod display name, category name), plus " +N" for more filters, and a Lazy Chest's Auto icon shows that filter's item (a category's own icon). Toggled by an **A** button next to the rules editor's name box, which is read-only while it's on. A typed name (rules editor or chest title) turns it off; the typed label is kept underneath and the item's custom name is never the auto name. Worked out on the server; Lazy Chests send it to clients in the update tag. |
| 58 | By Category / By Chest views (4.4) | Two more terminal tabs, between All Items and the Chest Manager (tabs: chest, bookshelf, Lazy Chest; the manager's icon became a book and quill). Both show collapsible sections built on the server (`TerminalGroups`, sent as `NetworkGroupsPayload` only while the tab is open). **By Category:** an item shows under **every** category that lists it (no single winner to explain), unlisted items under "Other", last; sections ordered by name. **By Chest:** one section per reachable storage, empty ones included, with the Chest Manager's name and icon plus the Lazy Chest's front icon. Clicks there carry the storage: taking uses only that storage, and storing (header or empty cell, holding an item) goes **straight into it, ignoring its filters and role**, like putting it in by hand. Collapsed state is client-side, kept for the game session; a search opens every section and also matches section names. |
| 59 | Server config and settings screen | Own JSON file `config/lazystorage-server.json` on both loaders (no loader config APIs or new dependencies), clamped on read. Settings: base range and the range of each Range Upgrade tier (-1 = whole dimension), max pearls (0-100), rows per pearl (1-3, so rows stay full), the four stack multipliers (1-64), unstackables per slot (1-64), Sort All ms per tick. Read when a world or server starts and fixed until the next start; sent to clients on join (tooltips, menus). Never loses items: chests save the multiplier and unstackables-per-slot they were laid out with (`Layout`) and are repacked in order when those differ; a chest that doesn't fit grows past the max pearls (up to a hard cap of 2727 visible slots); pearls above a lowered max are kept. Settings screen with Client and Server parts, from NeoForge's mods list and Fabric's Mod Menu (optional dependency): server settings are saved to the file on close (from the title screen or singleplayer) and read-only on someone else's server. |
| 60 | Exact filters | Supersedes decision 32's "later". A filter made from a stack with components (enchantments, damage, name...) remembers the stack (`FilterEntry.source`), and clicking it cycles item → **exact** (`=minecraft:id`, matches same item and components) → tags → mod → categories. Added as Item by default. Specificity: exact (5) beats item (4). Only from real items (cursor, Shift + click), not typed or picked. Tinted gold; tooltip shows the stack's details. |
| 61 | Rebindable sort key | Vanilla `KeyMapping` "Sort Lazy Chest" in a "Lazy Storage" category, unbound by default, and while unbound the middle mouse button sorts (changed after review: on Fabric vanilla keeps one mapping per key, so a middle-click default took middle-click away from Pick Block in the world). A bound mouse button works over the chest slots (creative middle-click on an item still picks it); a keyboard binding works anywhere in the chest screen. No automatic Mouse Tweaks / IPN detection: players bind another key instead. |
| 62 | Drag to reorder priority | In the Chest Manager, drag a loaded row (search empty) up or down within its role; the server (`ReorderMembersPayload`) renumbers that role's priorities top = n-1 ... bottom = 0. A press without movement still opens the rules editor. Mixed roles or unlinked positions are ignored. Typed priority stays the - / + buttons. |
| 63 | Icon buttons, Deposit only stored | Deposit and Only stored are 11 px icon buttons on the right of the terminal's inventory label row (a Storage panel under the crafting grid was tried first and dropped after playtest); tooltips name and explain them. An **Only stored** toggle under Deposit (client setting `depositOnlyStored`, also in the settings screen) makes Deposit store only item types (item + components) the network already holds (`DEPOSIT_STORED` action). |
| 64 | Sort buttons above the panel | On both the Lazy Chest screen and the terminal, the sort-order toggle (sort rule / view order, 37x11) and the sort icon button (Sort / Sort All, bars, 11x11; Sort All draws a progress bar) sit just above the panel's top edge, right-aligned 4 px in, like the tabs on the left (`client/TopButtons`). All terminal buttons are 11 px tall. Frees the title row (longer chest titles) and widens the terminal search box. Trial after playtest feedback. |
| 65 | Server safety limits (full review, 2026-11-28) | A modified client can't do more than the vanilla UI allows: chest clicks only accept vanilla's buttons (a bad hotbar-swap index used to delete items); custom payloads refuse spectators; terminal packets spend a per-tick budget (8, heavy actions 4) and the chest Sort button has a 4-tick cooldown. Synced data stays small: front icons are display-only copies (item + look components, glint kept), exact filters only keep sources up to 1 KB saved and at most 64 per storage, Chest Manager rows carry rules without sources, and the terminal's contents go in parts under 512 KB with By Category / By Chest sections sent as positions in them. Contents are cached on the controller for up to 10 ticks, shared by every open terminal. Fabric's Transfer API gets its own chest wrapper so counted stacks behave as on NeoForge. Config multipliers are kept rising from tier to tier. |
| 66 | Controller owner, auto-link | The controller records who placed it. Placing a storage next to a network only auto-links it for that owner (controllers without an owner keep auto-linking for everyone); others use the Linking Wand, which claim mods protect because it needs right-clicks on both blocks. Sneak + item actions on a Lazy Chest run late (Fabric: a later `UseBlockCallback` phase; NeoForge: low priority) and check `mayUseItemAt` / `mayInteract`. Remote access through a controller has no per-chest permission check in v1 (documented for server admins). |
| 67 | Release-jar check, nothing lost on config change | Found by an external test of the released Fabric jar: `NetworkMember.getBlockPos()` was only satisfied by Minecraft's inherited `BlockEntity.getBlockPos()`, which Fabric remaps (`method_11016`), so linking threw `AbstractMethodError` outside dev. Renamed to `memberPos()` with explicit implementations; `scripts/check_remap.py` now checks every built Fabric jar in CI. Also: items that still don't fit after a config change, even at the hard maximum size, are saved and dropped beside the chest once it's in the world, instead of only being logged. |

### 11.2 Still open (recommended defaults will be used unless changed)

| # | Question | Default |
|---|---|---|
| A | Max slots per Lazy Chest | **Decided:** 243 (27 + 24 pearls × 9) by default, configurable (decision 59). |
| B | Exact Lazy Chest recipe | **Decided:** shaped. Redstone in the corners, nuggets on the edges, chest in the centre. |
| C | Converting double chests with the Upgrade Kit | **Decided:** 2 kits make 2 single Lazy Chests (see decision 15) |
| D | Auto-link chests placed next to a linked chest/controller | **Decided: on** (decision 21) |
| E | Crafting: separate block or controller upgrade | **Decided:** neither, every terminal has the grid (decision 42) |
| F | Right-click in the controller grid | Half stack to cursor |
| G | Multiple controllers/terminals sharing one network | No in v1 (one controller per network) |
| H | Textures/art style | **Decided:** vanilla-like 16x, generated by `scripts/gen_textures.py` (decision 51) |
