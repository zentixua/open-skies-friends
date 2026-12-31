# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+894671bc82.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 894671bc. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `a5f0f48e914d27826d9d5d7089e88b72dbc22f1a3d5292349103244d54b1adf1` incoming-4.0.0-dev+894671bc82.jar
  sha256 `9e917c3c1420200d38825d0de569276c2af8586008632d074d99c7b595f9e370` zentix_explosions-4.0.0-dev+894671bc82.jar
  sha256 `1a3b3c33e866109671ab937a55f0cc90c3e9426c976fe5a129ee3c87aa203749` zentix_fires-4.0.0-dev+894671bc82.jar

Almighty (test build of 1.0.0, handed over before its release; the file keeps the name of alpha.6 so that it replaces it):
sha256 `2551c8cfac50fc1886ed87d60588a8d3eda5cd77a0c3a850f6fb20bd8e49287b` almighty-1.0.0-alpha.6+1.21.1-neoforge.jar
