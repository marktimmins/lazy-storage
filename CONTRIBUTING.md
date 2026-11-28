# Contributing to Lazy Storage

Thanks for helping! Bug reports, ideas, translations and pull requests are all welcome.

- **Bugs and ideas:** open an issue using one of the templates. Security problems (item duplication, server crashes
  from a client, protection bypasses): please report privately instead, see [SECURITY.md](SECURITY.md).
- **Translations:** add `common/src/main/resources/assets/lazystorage/lang/<locale>.json` with the same keys as
  `en_us.json`.
- **Code:** read the [README](README.md) (building, running, tests, the definition of done) and [CLAUDE.md](CLAUDE.md)
  (package layout, conventions, and gotchas learned the hard way). Design decisions are logged in [SPEC.md](SPEC.md),
  section 11; please open an issue before changing one.

Pull requests should build on both loaders and pass the GameTests on both (the Build workflow checks this), and
update the wiki in `docs/wiki` for anything a player would notice.

By contributing you agree that your contribution is licensed under the [MIT License](LICENSE).
