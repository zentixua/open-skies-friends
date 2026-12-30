# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+8389b3db58.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 8389b3db. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `1ccbb4030229c9962c8e2759b343faca2404428619f1d794e9ab96543f7571c9` incoming-4.0.0-dev+8389b3db58.jar
  sha256 `cae49cb7d23e30396daac73c48436b294c7f075a0f0cd57d434afe05e15bf17c` zentix_explosions-4.0.0-dev+8389b3db58.jar
  sha256 `d926824a0f3af05677dec681e229e544cf56a220cade66a098b43cf0e718537c` zentix_fires-4.0.0-dev+8389b3db58.jar
