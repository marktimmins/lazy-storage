# Lazy Storage: Mod Spec and Plan

> Status: **v1.0 release spec** (M0-M8 done, M9 in progress). Sections 1-10 are the original design from the first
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
| Multi-version strategy | One git branch per MC version (`main` = newest, `release/1.21.1`...; decision 93), with fixes cherry-picked between them. Version-sensitive code (item serialisation, networking, capabilities, GUI rendering) goes behind small internal interfaces, which keeps ports cheap. We could consider **Stonecutter** (multi-version in a single branch) once there are three or more versions. |
| Language | Java 21 with Mojang mappings + Parchment on 1.21.1; Java 25 with Minecraft's own (unobfuscated) names on 26.x (decision 92). |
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
  - plain words: by name or enchantment (decision 91)
  - `@mod`: by mod name
  - `#tag`: by item tag (e.g. `#c:ores`)
  - `$tooltip`: by tooltip text
  - `-term`: excludes matches
- **Sort the view by:** name, count, mod, or recently added. Ascending or descending.
- **Search sync with JEI / REI / EMI** (optional toggle).

### 4.2 Extract interactions (as requested)

Chest-like since decision 95 (left-click used to take 1, Ctrl as many as fit).

| Input | Action |
|---|---|
| Left-click | Take **one full stack** (normally 64) **onto the cursor**, like picking up a chest slot |
| Right-click | Take **half a stack** onto the cursor (vanilla-like) |
| Shift + left-click | Take **one full stack** **straight into the player's inventory** |
| Ctrl + left-click | Take **1** item **into the player's inventory** |
| Ctrl + Shift + left-click | Take **as many as fit** in the player's inventory |
| Middle-click (creative) | Vanilla clone behaviour, left alone |

All modifier keys can be rebound in the controls menu (Mac users don't have a convenient Ctrl).

### 4.3 Insert interactions

- Click the grid while holding an item on the cursor → insert it into the network (left: all of it, right: one).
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
- **Priority:** an integer, set only by the Chest Manager's order (decision 80): each storage gets its own, #1 the highest.
- **"Only accept items already present"** toggle. Handy for overflow-free organisation.
- **"Locked / Exclude from Sort All"** toggle, for chests the user wants left alone.

### 5.2 Insertion algorithm

When an item enters the network (through the controller, an import, or Sort All):

1. Find the **Filtered** storages whose filter accepts the item.
2. **If there are any matches** ("requested" item):
   1. Order them by **priority first** (higher first; changed by decision 77, was specificity first).
   2. Then by **specificity**: an exact-item whitelist beats an item, which beats a tag or text pattern, which beats a mod, which beats a category. So at equal priority a "Diamonds" chest beats a "Minerals" chest.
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
| **M9** | Release 1.0 | Modrinth + CurseForge, AutoModpack test, docs/wiki, localisation scaffold. **In progress (2026-11-28):** last features (decisions 60-64), full review and fixes (decisions 65-67), multiplayer playtest fixes (decisions 68-88), release workflow (`.github/workflows/release.yml`: publishes when the version changes on main), store page text, icon (`scripts/gen_icon.py`) and screenshot list in `docs/publishing/`. |
| **M10** | Port | Port up to the latest MC release. 1.20.1 backport on demand. **In progress (2026-12-12):** ported to 26.3 on both loaders, all GameTests pass (decision 92); first playtest done (2026-12-13: save upgrade, clicks, tabs fixed, decisions 94-96); retest passed. **2026-12-21:** ported to 26.4.1 (decision 97), builds and all GameTests pass on both loaders, waiting for a playtest. 1.20.1 backport not started. |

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
| 57 | Auto name | `auto_name` flag in `StorageRules`, **on by default since the multiplayer playtest (decision 70)** (so it rides along with the rules on the item and works for Connectors too). On a Filtered whitelist storage with filters, the shown name is the first filter's name (item name, tag translation or tidied path, mod display name, category name), plus " +N" for more filters, and a Lazy Chest's Auto icon shows that filter's item (a category's own icon). Toggled by an **A** button next to the rules editor's name box, which shows the auto name while it's on (read-only until decision 70). A typed name (rules editor or chest title) turns it off; the typed label is kept underneath and the item's custom name is never the auto name. Worked out on the server; Lazy Chests send it to clients in the update tag. |
| 58 | By Category / By Chest views (4.4) | Two more terminal tabs, between All Items and the Chest Manager (tabs: chest, bookshelf, Lazy Chest; the manager's icon became a book and quill). Both show collapsible sections built on the server (`TerminalGroups`, sent as `NetworkGroupsPayload` only while the tab is open). **By Category:** an item shows under **every** category that lists it (no single winner to explain), unlisted items under "Other", last; sections ordered by name. **By Chest:** one section per reachable storage, empty ones included, with the Chest Manager's name and icon plus the Lazy Chest's front icon. Clicks there carry the storage: taking uses only that storage, and storing (header or empty cell, holding an item) goes **straight into it, ignoring its filters and role**, like putting it in by hand. Collapsed state is client-side, kept for the game session; a search opens every section and also matches section names. |
| 59 | Server config and settings screen | Own JSON file `config/lazystorage-server.json` on both loaders (no loader config APIs or new dependencies), clamped on read. Settings: base range and the range of each Range Upgrade tier (-1 = whole dimension), max pearls (0-100), rows per pearl (1-3, so rows stay full), the four stack multipliers (1-64), unstackables per slot (1-64), Sort All ms per tick. Read when a world or server starts and fixed until the next start; sent to clients on join (tooltips, menus). Never loses items: chests save the multiplier and unstackables-per-slot they were laid out with (`Layout`) and are repacked in order when those differ; a chest that doesn't fit grows past the max pearls (up to a hard cap of 2727 visible slots); pearls above a lowered max are kept. Settings screen with Client and Server parts, from NeoForge's mods list and Fabric's Mod Menu (optional dependency): server settings are saved to the file on close (from the title screen or singleplayer) and read-only on someone else's server. |
| 60 | Exact filters | Supersedes decision 32's "later". A filter made from a stack with components (enchantments, damage, name...) remembers the stack (`FilterEntry.source`), and its options (a click cycled them until decision 71; now a list) are item → **exact** (`=minecraft:id`, matches same item and components) → tags → mod → categories. Added as Item by default. Specificity: exact (5) beats item (4). Only from real items (cursor, Shift + click), not typed or picked. Tinted gold; tooltip shows the stack's details. |
| 61 | Rebindable sort key | Vanilla `KeyMapping` "Sort Lazy Chest" in a "Lazy Storage" category, unbound by default, and while unbound the middle mouse button sorts (changed after review: on Fabric vanilla keeps one mapping per key, so a middle-click default took middle-click away from Pick Block in the world). A bound mouse button works over the chest slots (creative middle-click on an item still picks it); a keyboard binding works anywhere in the chest screen. No automatic Mouse Tweaks / IPN detection: players bind another key instead. |
| 62 | Drag to reorder priority | In the Chest Manager, drag a loaded row (search empty) up or down within its role; the server (`ReorderMembersPayload`) renumbers that role's priorities top = n-1 ... bottom = 0. A press without movement still opens the rules editor. Mixed roles or unlinked positions are ignored. Typed priority stays the - / + buttons. |
| 63 | Icon buttons, Deposit only stored | Deposit and Only stored are 11 px icon buttons on the right of the terminal's inventory label row (a Storage panel under the crafting grid was tried first and dropped after playtest); tooltips name and explain them. An **Only stored** toggle under Deposit (client setting `depositOnlyStored`, also in the settings screen) makes Deposit store only item types (item + components) the network already holds (`DEPOSIT_STORED` action). |
| 64 | Sort buttons above the panel | On both the Lazy Chest screen and the terminal, the sort-order toggle (sort rule / view order, 37x11) and the sort icon button (Sort / Sort All, bars, 11x11; Sort All draws a progress bar) sit just above the panel's top edge, right-aligned 4 px in, like the tabs on the left (`client/TopButtons`). All terminal buttons are 11 px tall. Frees the title row (longer chest titles) and widens the terminal search box. Trial after playtest feedback. |
| 65 | Server safety limits (full review, 2026-11-28) | A modified client can't do more than the vanilla UI allows: chest clicks only accept vanilla's buttons (a bad hotbar-swap index used to delete items); custom payloads refuse spectators; terminal packets spend a per-tick budget (8, heavy actions 4) and the chest Sort button has a 4-tick cooldown. Synced data stays small: front icons are display-only copies (item + look components, glint kept), exact filters only keep sources up to 1 KB saved and at most 64 per storage, Chest Manager rows carry rules without sources, and the terminal's contents go in parts under 512 KB with By Category / By Chest sections sent as positions in them. Contents are cached on the controller for up to 10 ticks, shared by every open terminal. Fabric's Transfer API gets its own chest wrapper so counted stacks behave as on NeoForge. Config multipliers are kept rising from tier to tier. |
| 66 | Controller owner, auto-link | The controller records who placed it. Placing a storage next to a network only auto-links it for that owner (controllers without an owner keep auto-linking for everyone); others use the Linking Wand, which claim mods protect because it needs right-clicks on both blocks. Sneak + item actions on a Lazy Chest run late (Fabric: a later `UseBlockCallback` phase; NeoForge: low priority) and check `mayUseItemAt` / `mayInteract`. Remote access through a controller has no per-chest permission check in v1 (documented for server admins). |
| 67 | Release-jar check, nothing lost on config change | Found by an external test of the released Fabric jar: `NetworkMember.getBlockPos()` was only satisfied by Minecraft's inherited `BlockEntity.getBlockPos()`, which Fabric remaps (`method_11016`), so linking threw `AbstractMethodError` outside dev. Renamed to `memberPos()` with explicit implementations; `scripts/check_remap.py` now checks every built Fabric jar in CI. Also: items that still don't fit after a config change, even at the hard maximum size, are saved and dropped beside the chest once it's in the world, instead of only being logged. |
| 68 | Wand: link a whole wall | Multiplayer playtest request. Sneak + right-click a Lazy Chest or Connector with the wand links it and every Lazy Chest or Connector connected to it face to face (flood fill, up to 256, each within range; storages linked to another controller move over, like a single click). If the whole group is already linked to this controller, it unlinks the group instead. To keep it from reaching across a claim border, Lazy Chests and Connectors now record who placed them (`Placer`, set on placement and by the Chest Upgrade Kit), and the fill only passes through storages placed by the clicking player, by whoever placed the clicked one, or of unknown placer (placed before this was recorded). |
| 69 | Sort All: passes and swaps | Playtest: a full General chest stopped Sort All early, leaving Filtered chests empty. Item types that couldn't move get another pass while the previous pass moved anything (up to 8 passes); "nowhere to go" is counted after the last. When every better storage is full, it swaps: one stack of an item the full destination holds and the source ranks at least as well moves to the source (so no item ends up worse off and the sort can't loop). The never-delete fallback chain is unchanged (back, anywhere in the network, drop at the controller). |
| 70 | Auto name on by default, name box editable | Playtest request. `StorageRules.DEFAULT` has auto name on. The codec now always writes `auto_name` and reads a missing one as off, so storages saved before keep their setting; a Lazy Chest placed from an anvil-named item without rules starts with it off. The name box is no longer read-only: typing over the auto name turns auto name off at once (the screen sends the toggle on the first edit and keeps the typing) and the typed name is sent as usual. |
| 71 | Filter options list | Playtest: cycling through many modded tags was slow. Clicking a filter made from an item opens a list of all its options (item, exact, tags, mod, categories; the current one marked); clicking one sets it (`SET_ENTRY`, checked on the server against `FilterEntry.options()`). The server sends each filter's options with the rules state (categories are server-only), at most 256 per filter. |
| 72 | Playtest fixes: refresh, buttons, outlines | Terminal: its own actions show on the next tick (was up to 10), and a linked Lazy Chest that changes (other players, hoppers) marks the controller's contents stale so terminals refresh within 2 ticks; other connected inventories are still checked every 10. Buttons in our screens drop keyboard focus on mouse release, so they no longer look stuck pressed. Locate and wand outlines draw into their own immediate buffers instead of the game's shared ones, which shader mods replace with deferred buffers. |
| 73 | Mouse Tweaks wheel tweak off in Lazy Chests | Playtest: scrolling a big Lazy Chest also moved the stack under the mouse into the inventory (Mouse Tweaks' wheel tweak). `LazyChestScreen` carries Mouse Tweaks' `@MouseTweaksDisableWheelTweak` (checked on the screen's own class). No dependency: a compile-only copy of the annotation lives in `common/src/stubs` (task `:common:compileStubs`), is on every compile classpath and is never packaged; without Mouse Tweaks the JVM ignores the missing annotation. |
| 74 | Functional Blocks and Transport categories, options list polish | Playtest: anvils, chests and boats fitted no category. Two more built-in categories: **Functional Blocks** (`%functional`: mostly tags so modded blocks join (`#c:chests`, `#c:barrels`, `#c:shulker_boxes`, `#c:player_workstations/*`, `#c:villager_job_sites`, `#minecraft:anvil`, `beds`, `signs`, `hanging_signs`, `banners`, `candles`), plus vanilla items with no shared tag; chests, barrels, crafting stations, anvils, beds, signs, banners, candles, lights, frames...) and **Transport** (`%transport`: `#minecraft:boats`, `#minecraft:chest_boats`, `#minecraft:rails`; minecarts by item, as there is no shared minecart tag; boats, chest boats, minecarts, rails, saddle, elytra; rails, saddle and elytra are also in Redstone / Armour). In the filter options list a cut-off name shows in full as a tooltip. The terminal's Deposit icon points up (inventory below, network above). |
| 75 | Enchanting and Potions split, one-column category list | Playtest. "Enchanting & Potions" (`%magic`) is replaced by **Enchanting** (`%enchanting`: enchanted books, enchanting table, bookshelves, books, experience bottles, lapis, anvils, grindstone, totem) and **Potions & Brewing** (`%potions`: `#c:potions`, potions, tipped arrows, bottles, brewing stand, cauldron, brewing ingredients). Pre-release, so `%magic` filters are not migrated: they match nothing and must be re-added. The category picker is one column so long names fit (it scrolls). |
| 76 | Text filters | Playtest request. A typed filter containing `*` is a **text pattern** on the item id: `*` matches any characters, the rest is literal, and it matches the whole id (`create:*`) or its path (`*slab*`, `oak_*`). On the id rather than the display name, so it works the same on servers (no client translations) and in every language. Allowed characters are those of an id plus `*`, at least one non-`*`, 64 at most. Specificity equal to a tag. Drawn with the first matching item; tinted brown. |
| 77 | Priority before specificity | Playtest: a broad `@minecraft` chest dragged low in the Chest Manager still took pickaxes from a higher "Tools" (`%tools`) chest, because a mod filter was more specific than a category. Supersedes 5.2's "specificity first": Filtered storages are now ordered by **priority first**, then specificity, then the usual tie-breaks (decision 33). With default priorities (all 0) nothing changes. |
| 78 | Expand / collapse all sections | Playtest request. On By Category and By Chest, an 11 px chevron button left of the view-order button collapses every section while any is open, otherwise expands them all (tooltip says which); Shift + click on a section header does the same, following that section. Client setting `sectionsCollapsed` (settings screen: "Terminal sections", default **Start expanded**) sets the starting state; the per-section state is kept as differences from it for the game session, and expand / collapse all reset those. Changing the setting resets the session state. |
| 79 | By Chest section icons | Playtest. A By Chest header shows one icon on the left, like By Category: the Lazy Chest's front icon, or the storage's block as an item when there is none (no front icon, or a connected inventory). The count is the only thing on the right. Supersedes decision 58's separate front-icon badge (`NetworkGroup.badge` removed). |
| 80 | Priority is the Chest Manager order | Playtest request. Every loaded storage gets a **unique** priority matching its row in the Chest Manager (roles in order Filtered, Overflow, General, Manual; then current priority, highest first; then name): the first row gets the highest number. The controller renumbers when the Chest Manager is shown and after a drag (`StorageControllerBlockEntity.normalizePriorities`), so newly linked storages join at the bottom of their role. Rows show their place as **#1, #2...** instead of "P5"; the rules editor's - / + buttons are gone (it says the Chest Manager sets the priority) and its `ADD_PRIORITY` action was removed. Row text: a Filtered storage shows "Filters: N" without the word "Filtered"; General is green. Jade / WTHIT no longer show priority numbers. Supersedes decision 62's per-role renumbering (drags still stay within a role). |
| 81 | Terminal fits the window height | Playtest request. The terminal shows as many grid rows as fit the window (keeping 13 px above for the top buttons and below), at least 6. The menu still lays its inventory slots out for 6 rows; the screen moves them on init (`Slot.y` made mutable: access transformer / access widener). The background repeats vanilla's chest row strip. Applies to every tab (All Items, sections, Chest Manager). |
| 82 | Faster Sort All | Playtest: ~27k items took ~8 s to Sort All even when nothing needed moving (the job rescanned every slot of every storage several times per item type: ~540 ms of work at 3 ms per tick). Now it counts each storage once per pass (item type → amount, by position) and recounts only the storages a move touched, or all of them when a remainder went "anywhere in the network"; insertion orders are remembered until a count changes or the tick ends, so results are exactly the same as before. Counts only guide choices: every move still simulates, extracts what's really there and puts back what doesn't fit, so a stale count (a player using a chest mid-sort) can make a move fail but never loses or duplicates items. `sortAllLargeNetwork` GameTest (12 chests, ~27,000 items, ~600 types) logs the times: already sorted 540 → ~10 ms, messy 750 → ~210 ms, same moves. |
| 83 | Total items on the terminal | Playtest request. "27,040 items" above the terminal's top-left corner (the top buttons are on the right), from the contents the client already has; tooltip adds the number of kinds. |
| 84 | Smelter connectors and the Smeltable category | Playtest request. A Storage Connector facing anything built on vanilla's `AbstractFurnaceBlockEntity` (furnace, blast furnace, smoker, modded furnaces on it) is a **Smelter**, detected automatically: not a storage (left out of the network, so Deposit / Sort All / the terminal never touch its slots). The controller services each Smelter every 20 ticks (`Smelters`): **collect** (rules `collect_output`, default on) moves the result slot, and a non-fuel left in the fuel slot (empty bucket), into the network by normal routing, leaving what doesn't fit; **feed** (role Filtered with filters) tops the input up to 8 with an item its filters accept **and** its furnace type can cook (`RecipeIndex`, recipes of the furnace's type), never mixing with what's in it; **fuel** (`keep_fuel`, default on, only while the input isn't empty) tops up the fuel already there to half-empty → full (coal/charcoal 8, coal block 1, blaze rod 6, dried kelp block 4, others 8), or picks the first of those the network holds, never wood. Items are only taken from Sort All's storages (not Manual or locked); remainders go back to the network, then are dropped at the controller. Roles: Filtered = all three, General / Overflow = fuel + collect, Manual = off. The rules editor shows "Add fuel when needed" / "Collect smelted items" in place of the two storage checkboxes and no priority; the Chest Manager shows "Smelter · Filters: N" with no rank. XP stays stored in the furnace, as with hoppers. **Smeltable** (`%smeltable`) is a new category: categories gained computed values `$smelting`, `$blasting`, `$smoking` (from the server's recipes, cached per item until recipes reload), `$fuel`, `$unstackable` and an `exclude` list; Smeltable = `$blasting` + `$smoking` minus `$unstackable`, i.e. ores, raw metals and food, but not logs, sand, cobblestone, clay or tools and armour that a plain furnace could smelt. |
| 85 | Smelter playtest fixes | A modpack's blasting recipes burned bread and beetroot into charcoal, and Smeltable (then "anything a blast furnace or smoker cooks") let them in. **Smeltable** is now `#c:ores`, `#c:raw_materials`, ancient debris and `$cooks_into_food` (food whose smoking or smelting result is food), minus `$unstackable`. Smelters also never feed food into a furnace unless that furnace's recipe turns it into food (`RecipeIndex.worthCooking`), whatever the filters. Smelters have no Overflow role (the role button goes General → Filtered → Manual; an old Overflow smelter acts and shows as General). Shorter texts: status "Smelter: Furnace", Chest Manager "Smelter · Fuel & output", and Chest Manager summaries are clipped before the row's icons; the empty priority row of a smelter's rules editor says what it does. The terminal now leaves 3 rows spare below what the window allows (amends decision 81: it was too snug). |
| 86 | Smelters tab | Playtest discussion: smelters have no priority, so they left the Chest Manager for their own fifth terminal tab (furnace icon). It reuses the Chest Manager's list (member list payload; `SHOW_SMELTERS` makes the server add a `SmelterStatus` to each smelter row while that tab is open). A row shows the name, a status line ("Cooking 62%", "Idle", "Out of fuel", "Output full", "Off"; red when stuck), the input and fuel as items, a power button (`EditMemberPayload.TOGGLE_SMELTER`: Manual ↔ Filtered, or General without filters) and Locate; click opens the rules editor; hover gives the slots and the reason it's stuck. Progress reads the furnace's `cookingProgress` / `cookingTotalTime` (access transformer / widener). The Chest Manager lists storages only. |
| 87 | Pre-push review fixes (one-agent review, 2026-11-29) | **Priority** is never copied onto a broken storage's item (so they stack again) and resets to 0 when a storage is unlinked or moves to another controller (it joins the bottom of its role there). **Terminal refresh:** only the item contents take the quick path after a linked chest changes; the Chest Manager / Smelters list and sections stay on the 10-tick refresh. **Smelters** look up fuel and input in the controller's shared contents instead of scanning every storage, and don't fuel an input the furnace can't cook (new status "Can't cook this"). **Text patterns:** the compiled-pattern and icon caches are bounded (1024). **Rules editor** actions are limited to 8 per tick per player, like the terminal's. **Wall-linking** never takes a storage linked to another controller unless the clicking player placed it, and the message counts only storages it changed. |
| 88 | Smelters: one spare fuel, full batches, keep in stock | Playtest request; amends decision 84. **Fuel:** only when the fuel slot is empty (and there's something cookable), and only **one** piece: the first of coal, charcoal, coal block, blaze rod, dried kelp block the network holds; player-placed fuel is left alone, never topped up. **Full batches** (`full_batches`, default on, Filtered smelters): feed only an empty input, exactly as many as one piece of fuel cooks (the fuel in the slot, else the one it would get: coal/charcoal 8, blaze rod 12, kelp block 20, coal block 80, lava 100; capped at a stack), and only once the network holds that many (else wait); off = up to 8 at a time, topped up below 4. **Keep in stock** (`stock_limit`, 0 = off, steps 16-8192 by - / + in a Filtered smelter's rules): don't feed an item while the network's count of its result plus everything every smelter of that controller has coming (inputs × result count, plus uncollected output; tallied once per service round and raised as each smelter is fed) reaches the limit; with full batches the overshoot is at most one batch, without them the amount is cut to what's missing. Placed per smelter, next to the filters that say what it cooks; a controller-wide per-item list was considered and not needed. Review fixes: network counts are taken once per service round (before collecting, and lowered as smelters take), a full batch is only taken when all of it is reachable (no partial take-and-return), a batch is skipped if the output slot couldn't hold its result, and with keep fuel off the batch assumes coal. Assumes vanilla cook times (one piece = its burn time / 200 items); modded furnaces with other speeds just burn an extra spare. |
| 89 | Versioning: automatic patch releases | The first release is **1.0.0**. `gradle.properties` `version` holds MAJOR.MINOR (its patch is ignored); the release workflow releases every push to `main` that changes the mod (`common`, `fabric`, `neoforge`, the build files) with the next free patch number from the `v<MAJOR.MINOR>.*` tags (1.0.0, 1.0.1, ...), building with `-Pversion`. Docs-only pushes don't release, and neither do changes to only the playtests and picture scenes (`fabric/src/gametest`, never in the jars; maintainer, 2026-12-24); a manual run of the workflow always does. MAJOR / MINOR bumps are made in `gradle.properties` when the maintainer asks. Release notes: a CHANGELOG.md section for that exact version if written (bigger releases), otherwise the commit subjects since the previous release. |
| 90 | Smelters: fuel only when needed | Playtest request; amends decision 88. No spare piece waits in the fuel slot any more. The fuel slot gets one piece (same fuels, same order) only when it's empty, the input is something the furnace can cook with room for the result in the output slot, and the burn left (`litTime`, access transformer / widener) is within one service interval (20 ticks) **and** too short to finish the input (input × cook time − progress; a burn of N ticks cooks only N − 1 more, because the furnace counts down first). Loading in that last second means the furnace lights the new piece the tick the old one runs out: no gap, no "Out of fuel" flicker, and nothing left over when a full batch ends with its piece. The rules checkbox is now "Add fuel when needed" (setting `keep_fuel` unchanged). |
| 91 | Terminal search: enchantments, tooltips, exclusions | Playtest request ("search mending"). Plain words match the name **or an enchantment** (applied or stored on a book; its name in the game's language and its id, so `mending` works in any language). SPEC 4.1's planned `$text` (anywhere in the tooltip: descriptions, lore, effects) and `-word` (leave out; also `-@mod`, `-#tag`, `-$text`) are added too. Plain words don't search whole tooltips, which would make short words match far too much. Enchantment and tooltip text is cached per stack (`storage/ItemSearch`; tooltips on the client in `client/TerminalSearch`) and dropped when new contents arrive. Same rules in By Category / By Chest. |
| 92 | Port to Minecraft 26.3 | Maintainer request. **Target:** 26.3 (NeoForge 26.3, Fabric Loader 0.20 + Fabric API, Java 25, the 26.3 MultiLoader-Template with `build-logic`). Minecraft is unobfuscated since 26.1, so there is no Parchment and no Fabric remapping (decision 67's jar check still runs but can no longer fail that way). **Branches:** the 1.21.1 code stays on its own branch; the port is a separate branch, merged into `main` (amended by decision 93: `main` is the newest Minecraft, 1.21.1 moves to `release/1.21.1`). **EMI dropped on 26.x:** it has no build after 1.21.1; JEI and REI stay. **Recipe filling (amends 45):** clients no longer know recipes (1.21.2+), so the terminal has its own recipe book (`client/TerminalRecipeBook`) and JEI / REI "+" send our `PlaceRecipePayload` (recipe id + max); the server looks the recipe up and runs the same `handlePlacement`. **Link and locate outlines:** drawn with vanilla gizmos (always on top) instead of our own render type. **NeoForge storage:** the Transfer API (`ResourceHandler<ItemResource>`), same rules as before (counted stacks never handed out whole). **GameTests:** data-driven test instances; `gen_test_holders.py` writes one `NeoForgeGameTests` registry list and Fabric `@GameTest` holders. **Categories:** a category's icon is made on demand, because item stacks can't be built while datapacks reload. Behaviour, saves and configs are otherwise unchanged. |
| 93 | Versioning across Minecraft versions | Maintainer decision, amends 89 (the Fabric API / Iris pattern). **Branches:** `main` is the newest Minecraft version (26.3; 26.4.1 since decision 97); each older one keeps its own branch `release/<minecraft version>` (`release/1.21.1`; one pattern for branch rulesets). New work lands on `main` and is cherry-picked to older branches as wanted. **Versions:** MAJOR.MINOR.PATCH plus the Minecraft version as build metadata, added by the build itself: `1.1.0+26.3`, `1.1.0+1.21.1`. The same MAJOR.MINOR means the same features on every branch; each branch counts its own patch numbers from its own tags (`v1.1.3+26.3`). Jars are `lazystorage-<loader>-<version>.jar`; store versions `<version>-<loader>`. Releasing is a job of the Build workflow (after the build and GameTests pass) for pushes to `main` and to `release/<minecraft_version>` (exactly, so a stray `release/` branch for another version never releases), so each branch releases from its own copy of the workflows (a `workflow_run` trigger would always use `main`'s). The workflow files are identical on every branch (they read the Minecraft and Java versions from `gradle.properties`), and only `main` releases become GitHub's "Latest". CHANGELOG sections are per MAJOR.MINOR (`## 1.1.0`), shared by all branches. The 26.3 port starts **1.1.0**. |
| 94 | Upgrading 1.21.1 saves | Found by the pre-merge review of the 26.3 port. Vanilla's data fixer only upgrades block entities and components it knows, so a Lazy Chest saved by 1.21.1 handed 26.3's codecs old-format stacks: renamed items (`chain` → `iron_chain`) and old enchantment/name formats were dropped. Our block entities now save a `DataVersion` (also in the chest's update tag); data without one came from 1.21.1 (3955). The chest's items and pending spills are read as raw tags and upgraded with vanilla's `item_stack` fixer (`chest/OldSaves`). Stacks inside our components (pinned front icon, exact filters), which also ride on items of unknown age, use a lenient codec: one that no longer decodes is upgraded from 1.21.1 and retried, and one that still fails becomes empty instead of breaking the whole item. Names are read as 1.21.1's JSON only without a `DataVersion`, so a label like `[Ores]` stays as typed. Amends decision 92's "saves unchanged". Filter item ids (`minecraft:chain`, `=minecraft:chain`) and filter icons saved by 1.21.1 go through vanilla's `item_name` rename fixes when the id is no longer known (found in the playtest: an old chain filter showed a barrier); an icon that's still unknown is dropped, not the filter. |
| 95 | Terminal clicks work like a chest | Playtest request (26.3 port), amends 4.2. Left-click takes a full stack onto the cursor, right-click half, Shift a full stack into the inventory, **Ctrl one item into the inventory**, Ctrl + Shift as many as fit (kept so nothing is lost). Holding an item, left-click stores all of it (even over the same item; no more topping up the cursor one at a time) and right-click stores one. Same on 1.21.1 and 26.3 (decision 93). Also found in that playtest: 26.3 numbers mouse buttons left 1, middle 2, right 3 (was 0/1/2), so every screen now uses `InputConstants.MOUSE_BUTTON_*` instead of numbers; the open tab no longer shows 26.3's "not allowed" cursor (`TabButton`). |
| 96 | Front icon slot on the rules tab | Playtest request, amends 56. The chest's rules tab shows the same front icon slot under the tabs, with the same clicks and item picker. Only when the editor is the chest's own tab (not from the Chest Manager or a connector). The slot isn't a menu slot there (the rules panel grows upwards): `RulesStatePayload` carries the icon and mode, and `ICON_CLICK` / `ICON_PICK` rules actions call the shared `FrontIconClicks`. The slot is drawn as a small chest front (the chest's dyed planks, wooden frame, tier-coloured corner brackets, and the front icon's iron frame and dark backdrop around the full-size item), so it reads as what the chest shows rather than a tab. Playtested: a framed or panel-joined slot read as the open tab, and a slot right of the panel had to clear the scrollbar, leaving a gap. The colour and tier reach the screen as `FrontIcon.look` (menu data / `RulesStatePayload.chestLook`). Switching between a chest's tabs (or terminal and rules) closes the old menu server-side without a close packet, so the client never drops into the world and the cursor stays put. Same on 1.21.1 and 26.3. |
| 97 | Port to Minecraft 26.4.1 | Maintainer request. **Target:** 26.4.1 (NeoForge 26.4.1 beta builds, the only ones so far; Fabric Loader 0.20.1 + Fabric API 0.170.0, Loom 1.19, Gradle 9.8.0; Java 25). Needs 26.4.1 or newer (not 26.4). Behaviour, saves and configs are unchanged; 26.3 worlds open as they are (our block entities save a `DataVersion`, decision 94). **GUI:** 26.4's draw calls no longer pass the mouse position or tick timing; screens read them from the draw context (`graphics.mouseX()`, `graphics.partialTicks()`). Container slots are widgets now (`SlotWidget`): the Lazy Chest's small counts above 99 and its "stored" tooltip line come from our own slot widget and tooltip provider instead of the removed `extractSlot` / `getTooltipFromContainerItem`. Slots are grouped by `Slot.Section`, and a group takes clicks anywhere in the box around its slots: the front icon slot (left of the panel, under the tabs) is its own section (`INPUT`), or the chest group's box covers the Rules tab (found in the playtest; `LazyChestTests.slotGroupsClearTheTabs`). The terminal's crafting grid is `INPUT` too, as in vanilla. The recipe book is a widget too; the terminal tells it where to sit (`TerminalRecipeBook.placeAt`) instead of passing a made-up screen size. **Registration:** screens, block entity renderers and item tint types are client registries (Fabric: `BuiltInClientRegistries`; NeoForge: `RegisterEvent`, keyed by the menu or block entity type's id). **Dyes:** `DyeColor` lost its colours, so the chest tints keep 26.3's values in `ChestColor`. **Optional mods:** JEI, REI and Jade have 26.4 builds; Mod Menu is a release candidate; WTHIT (NeoForge) and Architectury have none yet, so their 26.3 builds stay compile-only. **Branches:** merging into `main` moves `main` to 26.4.1 and releases it there (decision 93); whether 26.3 keeps a `release/26.3` branch is the maintainer's call. |
| 98 | Automated playtests | Maintainer request, after a chest tab that did nothing got past every GameTest. GameTests run on a server, so they can't see screens. The playtests (`fabric/src/gametest`, their own test mod, never packaged) use Fabric API's client GameTests: a real client makes a flat world and plays with real mouse and keyboard input, then checks both the client and the server. They cover placing blocks, chest and terminal tabs, moving stacks, sorting, renaming, upgrades, scrolling, filters, the wand, search and crafting. JEI and Jade are loaded, as in the dev client. **Fabric only:** NeoForge has no such tool for mods. The screens are shared code, so most bugs show on Fabric too; NeoForge's own registration and networking still need a manual check. **CI:** a `playtests` job in the Build workflow (virtual display, software graphics) uploads the screenshots. The workflow runs once per push: for pull requests (a newer push cancels the older run) and for `main` and the release branches (never cancelled); a branch without a pull request isn't checked (maintainer, 2026-12-24). The job doesn't hold back releases, which still need only the build and GameTests; that can change once it has proven stable. **Window size:** set with the game's own `--width`/`--height`, never the test API's `resizeWindow`, which only pretends (the maintainer's first Windows run lost its Vulkan device right after one). **Found on the first run:** that same chest tab, and Chest Manager rows that no longer opened a chest's rules (a left-click passed on as button 0, which is 1 since 26.3). |
| 99 | Visual checks on pull requests | Maintainer's decision: the playtests' screenshots are compared with approved ones (`fabric/src/gametest/expected`), **only on pull requests, not on older Minecraft branches and not locally** (a real graphics card draws slightly differently from GitHub's software graphics, which is the same every time). Differences appear as a comment on the pull request (expected, actual, difference) and the Build workflow's `screenshots` job fails until the maintainer either gets it fixed or adds the `screenshots-approved` label. The label makes that run's pictures the approved ones in a commit on the same pull request, because `main` takes changes only through pull requests, and comes off again so the next change asks again. That commit's checks wait until the maintainer clicks *Approve workflows to run* (GitHub's rule for commits a workflow pushes). **Only the maintainer approves.** The comment's pictures live on the `screenshot-reviews` branch, which only ever holds one commit. **Same picture every run:** `Playtester.screenshot` clears pop-ups and chat, waits for fading and easing to finish and stops the text cursor; the glint is still and random ticks are off (grass under a chest turned to dirt). Shrunk item icons (Jade's tool icon) are read a hundredth of a pixel off centre, because rounding used to pick one of two neighbouring pixels depending on where the game had stored the icon. Clicks are at least 300 ms apart, or the game may count a double-click. |
| 100 | Tests come with every change | Standing request from the maintainer: whoever builds a feature or fixes a bug, agents included, adds its tests in the same change without being asked. GameTests for logic, playtests for what a player does on the client, approved screenshots for looks, and usually more than one of them. What can't be tested automatically is listed in the pull request with steps to check by hand. The guide is in CLAUDE.md (Testing). Older Minecraft branches have GameTests only. |
| 101 | Wiki pictures take themselves | Maintainer request: use the playtest client to keep every picture in the docs current, in a pipeline of its own. `DocsPictures` (in the playtest mod, `-PdocsPictures`) builds each scene in a wooden room at 1920x1080, GUI scale 3, and crops it to the panel or view the page is about. Recipe pictures are drawn from the game's own recipe data (`RecipePicture`), so they can't go out of date. File names stay the same, because the store pages load some of them from `main`. **Pipeline:** the Docs pictures workflow runs when a mod change lands on `main`; pictures that look different go in one pull request (`main` takes changes only that way), which later runs update. Run by hand on another branch, it commits them there. It's separate from the approved playtest screenshots (decision 99): not a required check, never in the way of a merge or release. **Same picture every run:** animated textures, particles and flickering light stand still, cooking is frozen at a set progress, and only visible differences count. **Item pages:** the recipe comes straight after the facts table, because it's what people look up most. |
| 102 | The Modrinth page updates itself | Maintainer request, after the wiki's new pictures (decision 101). `docs/publishing/description.md` and `gallery.json` (pictures from `docs/wiki/images`, titles, captions, order) are the source of both store pages. The Store pages workflow copies them to Modrinth when they or a picture change on `main` (`scripts/update_modrinth.py`); on a pull request it only shows what would change. **Separate from releases**: `release.yml` is untouched. **Nothing written on the site is lost:** a description that doesn't match any version in git history stops the run, and gallery pictures with a title we don't use are left alone. **CurseForge** has no official way to edit a page from outside, so it stays copy and paste. |

### 11.2 Still open (recommended defaults will be used unless changed)

| # | Question | Default |
|---|---|---|
| A | Max slots per Lazy Chest | **Decided:** 243 (27 + 24 pearls × 9) by default, configurable (decision 59). |
| B | Exact Lazy Chest recipe | **Decided:** shaped. Redstone in the corners, nuggets on the edges, chest in the centre. |
| C | Converting double chests with the Upgrade Kit | **Decided:** 2 kits make 2 single Lazy Chests (see decision 15) |
| D | Auto-link chests placed next to a linked chest/controller | **Decided: on** (decision 21) |
| E | Crafting: separate block or controller upgrade | **Decided:** neither, every terminal has the grid (decision 42) |
| F | Right-click in the controller grid | **Decided:** half a stack to the cursor |
| G | Multiple controllers/terminals sharing one network | **Decided:** no in v1 (one controller per network; a storage belongs to one controller) |
| H | Textures/art style | **Decided:** vanilla-like 16x, generated by `scripts/gen_textures.py` (decision 51) |
