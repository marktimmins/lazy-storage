# Configuration

Lazy Storage has a settings screen and two config files.

## Settings screen

![The Lazy Storage settings screen](images/settings.png)

- **NeoForge:** Mods list → Lazy Storage → **Config**.
- **Fabric:** with [Mod Menu](https://modrinth.com/mod/modmenu) installed, Mods → Lazy Storage → the settings button.
  Without Mod Menu, edit the files below.

The screen has two parts:

| Part | Applies | Who can change it |
|---|---|---|
| **Client** | Straight away | You, always |
| **Server** | When you close the screen it's saved; it takes effect **the next time a world loads** | From the title screen or in singleplayer. On someone else's server you see that server's settings, read-only. |

Hover over a setting's box to see what it does and which values it accepts. A box turns red while what you've
typed isn't a valid value. **Reset server defaults** puts every server setting back to the default.

## Client settings

Stored in `config/lazystorage-client.json`.

| Setting | Default | What it does |
|---|---|---|
| Deposit only stored items (`depositOnlyStored`) | Off | The terminal's Deposit button only stores item types the network already holds. Also the **Only stored** button in the terminal. |
| Terminal sections (`sectionsCollapsed`) | Start expanded | Whether the By Category and By Chest sections start expanded or collapsed. You can still open and close them in the terminal. |
| Terminal search box (`terminalSearchAutofocus`) | Typing | **Typing:** the terminal's search box is selected when it opens, so you can type straight away (Esc closes). **Inventory key:** E closes the terminal; click the box to type. Also switched by the ⌨ / E button in the terminal. |

Lazy Chests sort on **middle-click**. To use another key or mouse button instead, bind **Sort Lazy Chest** in
Options → Controls → Key Binds → **Lazy Storage** (it's unbound by default, which means middle-click, so it never takes
middle-click away from Pick Block).

## Server settings

Stored in `config/lazystorage-server.json`. On a server, edit the file and restart the server. In singleplayer
the same file is used by every world (it isn't per world). See also [Server Admins](Server-Admins.md). Players get the
server's settings when they join (their tooltips show the server's numbers).

| Setting | JSON key | Default | Allowed |
|---|---|---|---|
| Controller range (blocks) | `range` | 64 | 1 to 1,000,000, or -1 for the whole dimension |
| Range with 1, 2, 3 Range Upgrades | `rangeUpgrades` | 128, 256, -1 (whole dimension) | Same as above |
| Max ender pearls per chest | `maxPearls` | 24 (243 slots) | 0 to 100 |
| Rows per ender pearl | `rowsPerPearl` | 1 (9 slots) | 1 to 3 |
| Iron, Gold, Diamond, Netherite Stack Upgrade multipliers | `stackMultipliers` | 2, 4, 8, 16 | 1 to 64 each |
| Unstackables per slot | `unstackablesPerSlot` | 16 | 1 to 64 |
| Sort All time per tick (ms) | `sortAllMillisPerTick` | 3.0 | 0.1 to 50 |

Values outside the allowed range are clamped, and a file that can't be read is replaced with the defaults.

### Changing settings on an existing world never loses items

- **Lower max pearls:** chests that already have more pearls keep them; you just can't add more.
- **Fewer rows per pearl:** a chest whose items no longer fit grows (gets extra pearls) until they do.
- **Different stack multipliers or unstackables per slot:** each chest is **repacked** the first time it loads with
  the new settings. Its items keep their order but may move to different slots, and it grows if it needs more room.
  In the extreme case where they don't fit even at the largest possible size, the rest drop on the ground beside the
  chest.
  Upgrades already in a chest use the new multiplier.
