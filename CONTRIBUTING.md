# Contributing to Lazy Storage

Thanks for helping! Bug reports, ideas, translations and pull requests are all welcome.

- **Bugs and ideas:** open an issue using one of the templates. Security problems (item duplication, server crashes
  from a client, protection bypasses): please report privately instead, see [SECURITY.md](SECURITY.md).
- **Translations:** add `common/src/main/resources/assets/lazystorage/lang/<locale>.json` with the same keys as
  `en_us.json`.
- **Code:** read the [README](README.md) (building, running, tests, the definition of done) and [CLAUDE.md](CLAUDE.md)
  (package layout, conventions, and gotchas learned the hard way). Design decisions are logged in [SPEC.md](SPEC.md),
  section 11; please open an issue before changing one.

Pull requests should build on both loaders, pass all the tests (the Build workflow checks this), and update the wiki in
`docs/wiki` for anything a player would notice.

**New features and bug fixes come with tests.** [CLAUDE.md](CLAUDE.md#which-tests-a-change-needs) has a short table of which
kind to add: GameTests for logic, automated playtests for what a player does on a screen, and screenshots for how it
looks. If something can't be tested automatically, say so in the pull request and list the steps to check it by hand.

By contributing you agree that your contribution is licensed under the [MIT License](LICENSE).
