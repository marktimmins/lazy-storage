# CLAUDE.md

Guidance for Claude (and other contributors) working on **Lazy Storage**, a Minecraft Java storage mod.

## Start here

- **[SPEC.md](SPEC.md) is the source of truth.** It holds the design, the milestone plan (M0–M10) and a
  **decision log** (section 11). Read the relevant section before changing behaviour. Never re-decide something
  the log already settles: ask the maintainer instead.
- **[docs/wiki/](docs/wiki/Home.md) is the player documentation.** Player-facing docs must always match the code.
- The maintainer playtests in the dev client and reports feedback, often with screenshots. Their feedback has changed
  decisions before (e.g. double chests were built, playtested, then removed). Expect iteration and keep changes
  small and testable.

## Definition of done (every change)

1. Code builds for **both** loaders: `./gradlew build`.
2. **Tests come with every feature and every bug fix, in the same change, without being asked** (standing request from
   the maintainer, SPEC decision 100). Pick them with [Which tests a change needs](#which-tests-a-change-needs), and finish
   by saying which tests you added, or what couldn't be tested and why. All of them pass: GameTests on **both** loaders, and
   the playtests where the branch has them.
3. **Wiki updated** for anything a player could notice: recipes → `Recipes.md`, shortcuts → `Controls.md`,
   mechanics → the feature's page, and remove 🚧 when a planned feature lands. This is a standing request from the
   maintainer.
4. **SPEC.md updated**: the decision log for any new or changed decision, and the milestone status line.
5. README status line, if the milestone changed.
6. Commit **only when the maintainer asks**. End commit messages with the co-author line from the session's
   instructions.

## Project facts

| | |
|---|---|
| Mod id / package | `lazystorage` / `com.lazystorage` |
| Minecraft | 26.4.1 on this branch (unobfuscated: Minecraft's own names, no Parchment, no remapping). 1.21.1 lives on `release/1.21.1` (SPEC decisions 92, 93, 97). Backport 1.20.1 only on demand. |
| Loaders | NeoForge 26.4.1 (beta builds) and Fabric (Loader 0.20 + Fabric API). No Forge. |
| Java | 25 (Temurin). If `./gradlew` can't find Java, set `JAVA_HOME` to a JDK 25 install. |
| Template | [MultiLoader-Template](https://github.com/jaredlll08/MultiLoader-Template), 26.x branch (shared build logic in `build-logic/`) |
| Licence | MIT |

## Layout

| Path | Contents |
|---|---|
| `common/` | ~all code, all assets and data. Vanilla code only: **no loader imports**. |
| `fabric/`, `neoforge/` | Entry points, platform-service implementations, client hooks, GameTest holders (Fabric: one `Fabric<Class>` per test class; NeoForge: one `NeoForgeGameTests` list) |
| `common/.../platform/services/IPlatformHelper.java` | Loader abstraction (menu types with open data, opening menus, sending packets, BE types, creative tabs). Implemented per loader and loaded via `META-INF/services`. |
| `common/.../registry/ModRegistry.java` | All registration, called from each loader in this order: data components → blocks → items → block entities → menus → creative tabs |
| `common/.../routing/` | Routing rules (SPEC 5): `StorageRules` (role, filters, priority) on every `NetworkMember`, `FilterEntry`, datapack `Categories`, the rules editor menu. The insertion order itself is `StorageNetwork.insertionOrder`. |
| `common/.../config/` | `ServerConfig`: balance settings (range, chest size, stack multipliers, Sort All speed), synced to clients on join |
| `common/.../block/`, `item/` | The blocks and items themselves (placement, use, tooltips) |
| `common/.../chest/` | Lazy Chest logic: block entity, menu, upgrades component, front icon, sort rules, colours |
| `common/.../storage/` | Storage network: controller (links), `NetworkMember` (anything linkable: Lazy Chest, Connector), `NetworkStorage` (any inventory: `LazyChestStorage`, loader `FabricItemStorage` / `NeoForgeItemStorage` via `IPlatformHelper.findItemStorage`), `StorageNetwork` (merged view, routing, built fresh per operation), `SortAllJob` (Sort All, ticked by the controller), `Smelters` (connectors on furnaces, serviced by the controller each second; `SmelterStatus` for the Smelters tab; `RecipeIndex` answers "can this furnace cook it"), terminal menu |
| `common/.../integration/` | Recipe viewers: `RecipeViewerSupport` (shared, no viewer imports), `jei/` (EMI has no build after 1.21.1, so it's gone on 26.x). Clients don't know recipes, so the terminal has its own `client/TerminalRecipeBook` and viewers' "+" sends `PlaceRecipePayload` (recipe id). REI's plugin is in `common/src/rei/java` (compiled by each loader against its REI build; NeoForge adds an annotated subclass). Fabric loads them via `fabric.mod.json` entrypoints. Jade/WTHIT: `BlockInfo` (shared lines) plus plugins in `common/src/overlay/java`, compiled by each loader like REI's (Jade: `@WailaPlugin` + Fabric `jade` entrypoint; WTHIT: `waila_plugins.json`). |
| `common/.../client/` | Screens, renderers, colour providers (registered by each loader's client entry point) |
| `fabric/src/gametest/` | Automated playtests on a real client, and the wiki's pictures (`DocsPictures`), as their own test mod (never packaged) |
| `common/src/stubs/` | Compile-only copies of optional mods' API annotations (e.g. Mouse Tweaks' `@MouseTweaksDisableWheelTweak`), built by `:common:compileStubs` and never packaged |
| `common/.../network/` | Custom payloads (registered in both loader entry points). S2C payload handlers live in `client/ClientPayloadHandlers`. |
| `common/.../test/` | GameTest bodies, shared by both loaders |
| `docs/wiki/` | Player wiki, the source of the GitHub wiki: `.github/workflows/wiki.yml` copies it there on every change to `main` (link `Page.md` in the repo; the sync strips `.md`). Sidebar: `_Sidebar.md`. One page per item (`Items.md` lists them). All images (screenshots, recipes, generated item pictures) live in `docs/wiki/images/`, also used for the store pages (keep their file names). All of them are generated: see *Wiki pictures* below. |
| `scripts/` | Dev helper scripts (`gen_textures.py`, `gen_icon.py`, `gen_test_holders.py`) |
| `docs/publishing/` | Store page text and gallery (`description.md`, `gallery.json`: `.github/workflows/store-pages.yml` copies them to Modrinth on every change to `main`, CurseForge is pasted by hand, SPEC decision 102), icon, release setup. Releases: `.github/workflows/release.yml` publishes every push to `main` (newest Minecraft) or a Minecraft branch (`release/1.21.1`) that changes the mod (`fabric/src/gametest` alone doesn't count), with the next patch number for that Minecraft version (`gradle.properties` `version` is MAJOR.MINOR; the build appends `+<minecraft_version>`, e.g. `1.1.0+26.3`, SPEC decision 93; bump it only when the maintainer asks, and add a `CHANGELOG.md` section for that version). Keep the workflow files identical on every branch. |

## Commands

```powershell
./gradlew build                          # both loaders
./gradlew :fabric:runClient              # dev client (offline, no login needed)
./gradlew :neoforge:runClient
./gradlew :neoforge:runGameTestServer    # headless GameTests, non-zero exit on failure
./gradlew :fabric:runGametest
./gradlew :fabric:runClientGameTest       # automated playtests: a real client clicks through the mod (-Pplaytest=chestTabs for one)
python scripts/gen_test_holders.py       # regenerate both loaders' GameTest holders
python scripts/gen_textures.py           # regenerate all textures
python scripts/gen_icon.py               # regenerate the mod icon (in-game 128px + docs/publishing 512px)
python scripts/check_remap.py            # check the built Fabric jar for remapping problems (CI; can't fail on 26.x, kept for 1.21.1)
./gradlew :fabric:runClientGameTest -PdocsPictures   # take the wiki's screenshots and recipe pictures (=terminal,recipes for some scenes)
python scripts/update_docs_pictures.py    # copy the ones that changed to docs/wiki/images (the Docs pictures workflow does both)
python scripts/gen_wiki_items.py         # regenerate the wiki's item pictures (docs/wiki/images/items) from the textures
```

- Dev clients load one recipe viewer, picked by `dev_recipe_viewer` in `gradle.properties` (`jei`, `rei`,
  `none`), or per run: `./gradlew :fabric:runClient -Pdev_recipe_viewer=rei`. Likewise `dev_info_overlay` (`jade`, `wthit`,
  `none`) picks the block info overlay. GameTest runs never load an overlay.

- Don't run `runServer` without asking. It needs the Mojang EULA accepted (`eula=true`), which is the maintainer's
  decision. GameTest servers don't need it.
- Dev clients keep running until closed. When you launch one for a check, close it afterwards (stop the Gradle
  task, then kill the leftover `java.exe` whose command line contains the repo path).

## Testing

### Which tests a change needs

Most features need more than one kind. Go down the list and add every kind that fits.

| What the change touches | Add | Where |
|---|---|---|
| Logic: storing, routing, sorting, upgrades, saving and loading, drops, settings, permissions | GameTest | `common/.../test/*Tests.java`, then `python scripts/gen_test_holders.py` |
| Anything a player does on the client: a button, tab, slot, key, text box, scrolling, using an item on a block | Playtest that does it with real input and checks the result, on the server too where it changes something there | `LazyStoragePlaytests` |
| How something looks: a new or changed screen, tab, popup, tooltip, block, outline | `player.screenshot("name")` in a playtest, one per state worth seeing | same playtest; the maintainer approves the picture on the pull request |
| A bug fix | A test that fails without the fix, of the kind that would have caught it | as above |
| Only docs, comments or a refactor with no change in behaviour | Nothing new; the existing tests still pass | |

- **Test what could go wrong**, not only the happy path: full and empty chests, the wrong item, an unlinked or unloaded
  chest, one more than fits.
- **A change to existing behaviour changes its tests too.** Never delete or weaken a failing test to get a pass: decide
  whether the code or the test is wrong, and say so.
- **Branches without `fabric/src/gametest`** (older Minecraft versions) have GameTests only. Cover the logic there, and list
  the screen parts for the maintainer to check by hand. When a fix goes to several branches, its tests go too, where
  they can run.
- **When something can't be tested automatically** (NeoForge's own client code, other mods' screens, real multiplayer,
  sound, how it feels to play), test the logic underneath, then give the maintainer short steps to check the rest by
  hand: what to do and what should happen. Put them in the pull request. Never skip a test silently.

### How the tests work

- Test bodies live in `common/.../test/*Tests.java` (`LazyChestTests`, `NetworkTests`, ...) as
  `public static void name(GameTestHelper)` methods, using the empty 3x3x3 structure
  `data/lazystorage/structure/empty.nbt`. Blocks may be placed slightly outside it (e.g. x = -1) if needed.
- In GameTest coordinates (0,0,0) is the structure block; the structure is x 0..2, y 1..3, z 0..2, surrounded by
  barrier walls at x/z = -1 and 3 and a ceiling at y = 4. Placing at x = -1 replaces a barrier, which is fine.
- `ServerConfig.runWith(values, body)` runs a test body under other settings; use it only around synchronous code
  (never around `succeedWhen` / sequences). NeoForge GameTests run in `neoforge/build/gametest`, so they never read
  the dev client's config.
- Each loader needs a holder: GameTests are data-driven, so NeoForge registers each test as a `TEST_FUNCTION` plus a
  `FunctionGameTestInstance` (`NeoForgeGameTests`), and Fabric uses `@GameTest` methods + the `fabric-gametest` entrypoint. **Don't edit the holders by hand.** Run
  `python scripts/gen_test_holders.py` after adding, removing or renaming a test or test class. It regenerates
  every holder and the Fabric entrypoint list.
- **Automated playtests** (`fabric/src/gametest`, SPEC decision 98) drive a real client with real mouse and keyboard input:
  placing blocks, tabs, moving stacks, the terminal. Add one to `LazyStoragePlaytests` for anything a click does on a
  screen; `Playtester` has the hands (`clickTab`, `clickSlot`, `placeByHand`, ...). They run on Fabric only (NeoForge has no
  such tool for mods), in the Build workflow's `playtests` job, which uploads the screenshots.
- **Approved screenshots** (SPEC decision 99): on a pull request, the `screenshots` job compares each `player.screenshot(...)` with
  `fabric/src/gametest/expected` and comments the differences. Say in the pull request which pictures should change and why.
  Only the maintainer adds the `screenshots-approved` label or approves pictures: never do it for them, and never commit to `expected` by
  hand. A picture that differs between runs of the same code is a flaky playtest: fix what moves, don't raise the tolerance.
  Dates move pictures too: vanilla draws chests as presents from 24 to 26 December, so the playtest mod turns that off
  (`playtest/mixin/SpecialDatesMixin` for placed chests, everyday `assets/minecraft/items/*chest.json` for chest items).
- Run both loaders' GameTests, and the playtests for anything on the client, before saying something works. If you can't run
  them where you are, push and wait for the Build workflow. It runs for pull requests, not for a branch on its own: open a
  draft pull request, or start it by hand (Actions > Build > Run workflow). A newer push cancels the older run.

## Wiki pictures

- **Never add or edit a picture in `docs/wiki/images` by hand** (SPEC decision 101). `DocsPictures` (`fabric/src/gametest`) builds
  each scene in the real game and names its picture like the file; `gen_wiki_items.py` draws `images/items`.
- **A new or changed feature that deserves a picture:** add a scene or a `...Picture("name")` call, and show
  `images/name.png` on the page. Recipes: add the id to `DocsPictures.recipes()`.
- **They refresh themselves:** after a mod change lands on `main`, the Docs pictures workflow opens (or updates) a pull
  request with the pictures that look different. To have them in your own pull request, run that workflow on its branch.
  They are separate from the approved playtest screenshots and never block a pull request.
- Scenes must come out the same every time: freeze the game (`freeze()`) for anything that cooks or counts, and never
  show the time, random items or particles.
- Item pages keep the same order: what it is, the facts table, **Recipe**, then how to use it.

## Gotchas learned the hard way

- **Construct blocks/items inside the register callbacks**, never in static initialisers. NeoForge freezes
  registries outside `RegisterEvent`.
- Vanilla `MenuType`'s constructor, `BlockEntityType.BlockEntitySupplier`, `MenuScreens.register` and
  `BlockEntityRenderers.register` are **not accessible from `common`**. Go through `IPlatformHelper` or the loader
  modules.
- **Never use `ContainerHelper.saveAllItems`/`loadAllItems` for big inventories.** It stores slot indices as a
  byte (max 255). `LazyChestBlockEntity` has its own int-slot format and reads old byte-slot saves.
- **`minecraft:container` item component caps at 256 slots.** Lazy Chest contents never go on the item; they
  spill on break. Upgrades, colour and label ride along via the loot table's `copy_components` / `copy_state`.
- On load, a chest grows (adds pearls) to fit any saved item beyond its capacity, so balance changes never delete
  items. Keep that guarantee.
- `BaseContainerBlockEntity` has no name setter. `LazyChestBlockEntity` keeps its own `customName` and overrides
  the name methods.
- Inside a `Slot` subclass, `container` means `Slot.container`. Use `Outer.this.container` when you mean the menu's.
- Client menus: slot contents can arrive **before** synced `ContainerData`. Viewport slots only bounds-check in
  `getItem`/`set` and use the synced size for `isActive`.
- Simple GUI actions use vanilla `clickMenuButton` ids (no packet needed). Anything carrying data (e.g. rename)
  needs a `CustomPacketPayload` registered on **both** loaders.
- **Access to non-public vanilla members from `common`:** add the entry to **both**
  `common/src/main/resources/META-INF/accesstransformer.cfg` (NeoForge) and
  `common/src/main/resources/lazystorage.accesswidener` (Fabric). Note that NeoForge's own sources already make
  some members public that vanilla doesn't, so check the *vanilla* sources jar when deciding.
- **World outlines (links, Locate):** use vanilla gizmos, added each client tick (Fabric
  `ClientTickEvents.END_CLIENT_TICK`, NeoForge `ClientTickEvent.Post`):
  `Gizmos.cuboid(aabb, GizmoStyle.stroke(argb, width)).setAlwaysOnTop()` draws through walls. See `client/LinkHighlights`.
- **Block entity renderers are extract-then-submit:** copy what you need into a `BlockEntityRenderState` in
  `extractRenderState`, then draw only from that state in `submit` (see `client/LazyChestRenderer`). Block render layers
  come from the texture's transparency; there's no render-layer registration any more.
- **Unicode symbols in the GUI** (e.g. ⌨) often only exist in the tiny fallback font. Draw small icons as pixel
  art with `GuiGraphics.fill` (see the pencil in `LazyChestScreen` and the keyboard in `ControllerScreen`).
- To check a vanilla signature, look in `common/build/moddev/artifacts/vanilla-26.4.1-*.jar`. Since 26.x it holds
  classes only (no sources jar): `javap -public` or decompile with Vineflower (Maven Central). NeoForge's and Fabric
  API's own code is on GitHub (`neoforged/NeoForge` branch `26.4.x`, `FabricMC/fabric` branch `26.4.1`). Do this
  before guessing.
- **Network links are two-sided.** The controller stores chest positions, and each chest stores
  `controllerPos`. A link only counts when both agree. `StorageControllerBlockEntity.network()` skips unloaded
  chunks (offline, not lost) and prunes loaded positions that no longer hold an agreeing chest.
- The controller terminal grid is **virtual**: it isn't made of menu slots. Contents go server→client via
  `NetworkContentsPayload` (the By Category / By Chest sections via `NetworkGroupsPayload`), and clicks go client→server via `ControllerActionPayload` (with an optional storage position from By Chest). Cursor and inventory
  changes sync back through vanilla menu syncing.
- **Sneak + right-click with an item never reaches `Block.useItemOn`** (vanilla skips the block when the
  player sneaks holding something). Item-on-chest actions live in `LazyChestInteractions` and are called from
  each loader's right-click-block event (Fabric `UseBlockCallback`, NeoForge `PlayerInteractEvent.RightClickBlock`).
  Items that should work on a plain click (the wand) return `SKIP_DEFAULT_BLOCK_INTERACTION` from `useItemOn`, so
  their `Item.useOn` runs.
- **Virtual stacks (SPEC 3.4):** the `Container` view exposes *real*, vanilla-sized slots. A visible slot is a
  group of `multiplier` real slots that must hold one item type (`canPlaceItem`); use the chest's group helpers
  (`groupDisplay`, `insertIntoGroup`, `removeFromGroup`) rather than real indices when you mean what the player sees.
- **Counted stacks:** an undamaged unstackable item (max stack 1) can sit in a real slot with a count up to 16. Use
  `container.getMaxStackSize(stack)`, never `stack.getMaxStackSize()`, for how much a Lazy Chest slot holds, and
  never hand such a stack out whole: `removeItem`, the NeoForge handler and network extraction cap at the item's
  own max.

- **Never name our interface methods like Minecraft methods that classes inherit** (e.g. `getBlockPos()` on a
  block-entity interface). In dev everything uses Mojang names, but the released Fabric jar remaps Minecraft's names
  (`method_11016`) and not ours, so the inherited method stops matching: `AbstractMethodError` in real installs only,
  and GameTests can't see it. Implement interface methods explicitly (`NetworkMember.memberPos()`).
  `scripts/check_remap.py` checks the built jar. (26.x isn't obfuscated, so this can't happen there, but keep the habit
  for the 1.21.1 branch.)
- **Mod jars built with a newer Fabric Loom fail the Fabric build** ("Mod was built with a newer version of Loom").
  Check a dependency's `Fabric-Loom-Version` manifest entry before bumping it (that's why JEI is pinned, SPEC decision 47).
- **A widget registered with `addWidget`/`addRenderableWidget` takes clicks whenever it is visible (`isVisible()`), drawn or not.**
  Popups (e.g. `ItemPicker`'s search box) must `setVisible(false)` while closed, or they silently swallow clicks on
  the slots underneath.
- **Mouse buttons on 26.x are LEFT 1, MIDDLE 2, RIGHT 3** (1.21.1: 0/1/2). Always compare with
  `InputConstants.MOUSE_BUTTON_*`, never numbers. Container clicks (`slotClicked`) still take vanilla's 0/1 buttons.
- **An inactive widget shows a "not allowed" cursor on 26.x.** Tabs use `client/TabButton`, which skips it for the
  open (inactive) tab. Draw tab icons after `super.extractRenderState`, or the buttons cover them.
- **Popups drawn over slots start a new GUI stratum** (`graphics.nextStratum()`). The GUI has no z heights any more;
  later strata draw over earlier ones, slot counts included. See `ItemPicker.render`.
- **Vanilla never data-fixes our block entities' contents** (only block entities and components it knows). Our block
  entities save a `DataVersion`; read saved stacks through `chest/OldSaves` (raw tag → vanilla's `item_stack` fixer
  → codec), and use `OldSaves.LENIENT_STACK` for stacks inside our own components (SPEC decision 94). Test with a
  hand-built old-format tag (`LazyChestTests.oldWorldChestUpgrades`).
- **Jade data providers can't draw** (since 1.21.6): a provider registered with `registerBlockDataProvider` that also
  implements `IComponentProvider` crashes the game at startup. Keep the two halves separate, sharing one id
  (`LazyJadePlugin`). GameTests never load overlays, so start a dev client after touching a plugin.
- **`pack.mcmeta` declares a format range** (`min_format`/`max_format`, since 1.21.9). The mod's pack is assets and
  data in one, so the range spans both: resource 104 to data 129 on 26.4.1 (`version.json` in the vanilla jar).
- **Item stacks can't be created while datapacks reload** ("Components not bound yet"). Keep the `Item` and build the
  stack on demand (see `routing/Category.icon()`).
- **Screens, block entity renderers and item tint types are client registries** (26.4): Fabric registers into
  `BuiltInClientRegistries.MENU_SCREEN` / `BLOCK_ENTITY_RENDERER` / `ITEM_TINT_SOURCE_TYPE`; NeoForge through
  `RegisterEvent` with `ClientRegistries.*`. Screens and renderers use their menu / block entity type's id.
- **Draw methods get no mouse position or tick timing** (26.4): read `graphics.mouseX()`, `graphics.mouseY()` and
  `graphics.partialTicks()`. `AbstractWidget.extractRenderState` is final: override `extractWidgetRenderState`.
  Use `setVisible()` / `isVisible()` and `isHighlighted()` (was `visible`, `isHoveredOrFocused()`).
- **Container slots are widgets** (26.4, `SlotWidget`): draw or tooltip a slot differently by overriding
  `updateSlotWidgets` (see `LazyChestScreen.ChestSlotWidget`); `getHoveredSlot()` returns the widget, and
  `slotClicked` takes it. Slot widgets copy the slot's position when made, so call `updateScreenPositions()` after
  moving `leftPos` in `init`.
- **`DyeColor` has no colours** since 26.4: `ChestColor.tint()` keeps 26.3's values.
- **NeoForge menu open data** goes through the provider's `writeClientSideData` (`NeoForgePlatformHelper.openMenu`).
- **Terminal slot order matches vanilla's crafting table** (result 0, grid 1-9, inventory 10-45). The recipe book
  and recipe viewers rely on it.

## Conventions

- Client-only settings go in `client/ClientConfig` (JSON in `config/lazystorage-client.json`, same on both loaders).
  Prefer an in-game toggle where the setting applies, in addition to the file.
- Gameplay balance goes in `config/ServerConfig` (`config/lazystorage-server.json`): read at world/server start,
  synced to clients on join, edited in `client/LazyConfigScreen`. Read values through it, never as constants.
  Anything that changes a chest's real-slot layout must keep the `Layout` repack on load working (decision 59).
- Player text goes in `assets/lazystorage/lang/en_us.json`. No hard-coded English in code. A literal `%` in a lang string
  must be written `%%` (`%c`, `%o`... are read as placeholders and break the text).
- Textures are generated by `python scripts/gen_textures.py` (16x, drawn in code; `--preview out.png --vanilla DIR`
  writes an 8x preview sheet). Edit the script, not the PNGs. The Lazy Chest body stays vanilla birch planks so it
  can be dyed and follows resource packs; our frame is an untinted cutout overlay, and the corner brackets a greyscale overlay tinted by the `tier` block state (`LazyStorageClient.cornerTint`, kept in step with `CORNER_TINTS` in the script).
- Keep public behaviour identical on both loaders. Loader differences belong only in the platform layer.
