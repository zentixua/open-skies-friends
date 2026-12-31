# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+b25885e8ed.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` b25885e8. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `01af47ae39403f656bb7133a6e589160d5be1d1c8ca37f11f951b0531dbde662` incoming-4.0.0-dev+b25885e8ed.jar
  sha256 `eef47b45cc4edb67968dc1170b195f334609110717cb9155936d94a711c34082` zentix_explosions-4.0.0-dev+b25885e8ed.jar
  sha256 `1916cbb61679acf3764ba8d12fdad241ecd0ba6ba4ffda5ad954d465c78b03ee` zentix_fires-4.0.0-dev+b25885e8ed.jar

Almighty (test build of 1.0.0, handed over before its release; the file keeps the name of alpha.6 so that it replaces it):
sha256 `ac83c12526b6121f45c7ac362ccc1f1c67685b99a2ec21c0c1016a04b786e518` almighty-1.0.0-alpha.6+1.21.1-neoforge.jar
