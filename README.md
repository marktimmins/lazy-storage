# Lazy Storage

Lazy, rule-driven storage for Minecraft Java: upgradeable chests, a wireless Storage Controller that shows
everything in one place, and network-wide auto-sorting by filters, categories and priorities.

[![Build](https://github.com/marktimmins/lazy-storage/actions/workflows/build.yml/badge.svg)](https://github.com/marktimmins/lazy-storage/actions/workflows/build.yml)

- **Player guide:** the [wiki](https://github.com/marktimmins/lazy-storage/wiki) (source in [docs/wiki](docs/wiki/Home.md))
- **Changes:** [CHANGELOG.md](CHANGELOG.md) · **Issues:** https://github.com/marktimmins/lazy-storage/issues
- **Design and decisions:** [SPEC.md](SPEC.md)

## Installing

Minecraft 26.4.1 on **NeoForge** or **Fabric** (with Fabric API). Install the jar on the **server and every client**.
Server owners: see [Server Admins](docs/wiki/Server-Admins.md).

## Status

**M9: Release 1.0** in progress: store pages, release workflow and docs. Milestones M0-M8 are done (see SPEC.md). **M10:** this branch is the 26.4.1 port (decision 97), waiting for a playtest. 26.3 was ported earlier (decision 92).

## Layout

Built on the [MultiLoader-Template](https://github.com/jaredlll08/MultiLoader-Template) (26.4 branch). The 1.21.1 version lives on the `release/1.21.1` branch.

| Module | Contents |
|---|---|
| `common/` | Almost all code and all assets/data. Vanilla (Mojang-mapped) code only. |
| `fabric/` | Fabric entry point and platform-service implementations. |
| `neoforge/` | NeoForge entry point and platform-service implementations. |

Loader-specific behaviour goes behind interfaces in `common/.../platform/services`, implemented per loader and
loaded with `ServiceLoader` (see `META-INF/services`). The package layout is described in [CLAUDE.md](CLAUDE.md).

## Building

Requires JDK 25. Gradle is downloaded by the wrapper.

```powershell
./gradlew build
```

Jars land in `fabric/build/libs` and `neoforge/build/libs`.

## Running in dev

```powershell
./gradlew :fabric:runClient
./gradlew :neoforge:runClient
./gradlew :fabric:runServer
./gradlew :neoforge:runServer
```

A dev server needs you to accept the [Minecraft EULA](https://aka.ms/MinecraftEULA) first (`eula=true` in its
`eula.txt`). Dev clients load one recipe viewer and one block-info overlay, picked by `dev_recipe_viewer` and
`dev_info_overlay` in `gradle.properties` (or per run, e.g. `-Pdev_recipe_viewer=rei`).

## Tests

Headless in-game GameTests. They share test bodies in `common/.../test`, with a thin holder per loader.
Each command exits non-zero if a test fails:

```powershell
./gradlew :neoforge:runGameTestServer
./gradlew :fabric:runGametest
```

Automated playtests (`fabric/src/gametest`) start a real Fabric client that loads a world and clicks through the basic
use cases: placing blocks, swapping tabs, moving stacks in and out of chests and the terminal. A game window opens and
plays by itself (it ignores your mouse and keyboard, so you can keep working). GitHub Actions runs them on every pull request and on `main`. On pull
requests it also compares the screenshots with the approved ones and comments any difference; the maintainer's
`screenshots-approved` label accepts them.

```powershell
./gradlew :fabric:runClientGameTest
./gradlew :fabric:runClientGameTest -Pplaytest=chestTabs   # just one
```

Screenshots are saved in `fabric/build/run/clientGameTest/screenshots`.

The same client takes the wiki's pictures (`-PdocsPictures`). GitHub Actions retakes them when the mod changes on `main`, and
opens a pull request with the ones that look different.

## Contributing

Pull requests are welcome. Before opening one:

1. Both loaders build: `./gradlew build`.
2. All tests pass (commands above), and new behaviour and bug fixes come with tests: GameTests for logic, playtests for
   what a player does on a screen, screenshots for looks. [CLAUDE.md](CLAUDE.md#which-tests-a-change-needs) says which
   to add and how.
3. Player-visible changes update the wiki in `docs/wiki` (recipes, controls, mechanics), and design decisions go in
   SPEC.md's decision log.
4. Player text goes in `common/src/main/resources/assets/lazystorage/lang/en_us.json`, never hard-coded.
5. Textures and the icon are drawn in code: edit `scripts/gen_textures.py` / `scripts/gen_icon.py` and rerun them;
   don't edit the PNGs.

Translations are welcome: add `assets/lazystorage/lang/<locale>.json` with the same keys as `en_us.json`.
Releases are automated, see [docs/publishing](docs/publishing/README.md).

## Target versions

Minecraft 26.4.1 · NeoForge 26.4.1 (beta) · Fabric Loader 0.20 + Fabric API. Versions live in `gradle.properties`.

## Support

If Lazy Storage saves you time and you'd like to say thanks:

[![Support me on Ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/marktimmins)

## License

[MIT](LICENSE)
