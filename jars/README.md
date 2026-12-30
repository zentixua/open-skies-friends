# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+c5fb77cfaa.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` c5fb77cf. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `7667ec64c559de698a7d83cc987cf4fcec56c7ff0f9adfdf0d3409e30a8fa09e` incoming-4.0.0-dev+c5fb77cfaa.jar
  sha256 `f5b8fed6f48c16491a9cebfd042ef7720e28a2d952ea821b51166615700c4878` zentix_explosions-4.0.0-dev+c5fb77cfaa.jar
  sha256 `545d2d90619559eca04c139914a62642c644b6cecd9e46bb4bd176904d6cb471` zentix_fires-4.0.0-dev+c5fb77cfaa.jar

Almighty (test build of 1.0.0, handed over before its release; the file keeps the name of alpha.6 so that it replaces it):
sha256 `3b7989a378ae2700403f69d9f9abec1c3776dde1f6a737fa76f492ea6d7d74ca` almighty-1.0.0-alpha.6+1.21.1-neoforge.jar
