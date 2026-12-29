# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.0.2.jar`: Open Skies Diagnostics 1.0.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `8cb73d9ec03dbe7973a2376ffb8622e891f68cb5dd9a482c3f51073349b7496a`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+4f5b2bd009.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 4f5b2bd0. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `04303f471beb003b4ba0ab115fdf327b39063c00de28933f64813a1b59438b6a` incoming-4.0.0-dev+4f5b2bd009.jar
  sha256 `6bbf3dc1e9c9b6c107090d7f9b7ec77c51d71bd1521f604f2747fe04a0f03afc` zentix_explosions-4.0.0-dev+4f5b2bd009.jar
  sha256 `c44d436524e8d52f6a0797567b9cd06dd4ec97947c48615de4f1369f80c760a2` zentix_fires-4.0.0-dev+4f5b2bd009.jar
