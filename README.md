# Lazy Storage

Lazy, rule-driven storage for Minecraft Java: upgradeable chests, a wireless Storage Controller that shows
everything in one place, and network-wide auto-sorting by filters, categories and priorities.

See [SPEC.md](SPEC.md) for the full design and milestone plan.

## Status

**M0: project skeleton.** Placeholder blocks only (Storage Controller, Lazy Chest, Storage Connector, Linking Wand).

## Layout

Built on the [MultiLoader-Template](https://github.com/jaredlll08/MultiLoader-Template) (1.21.1 branch).

| Module | Contents |
|---|---|
| `common/` | Almost all code and all assets/data. Vanilla (Mojang-mapped) code only. |
| `fabric/` | Fabric entry point and platform-service implementations. |
| `neoforge/` | NeoForge entry point and platform-service implementations. |

Loader-specific behaviour goes behind interfaces in `common/.../platform/services`, implemented per loader and
loaded with `ServiceLoader` (see `META-INF/services`).

## Building

Requires JDK 21. Gradle is downloaded by the wrapper.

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

## Target versions

Minecraft 1.21.1 · NeoForge 21.1 · Fabric Loader 0.16 + Fabric API. Versions live in `gradle.properties`.

## License

MIT
