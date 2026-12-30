# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+8b0c930819.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 8b0c9308. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `3e18d19c73df45a954cc32c3b81d8e7fcc404cccbbca98dae74fdfc8f750568a` incoming-4.0.0-dev+8b0c930819.jar
  sha256 `598290c8b7fa3f1bed5f36b32c3d4b79fb68c8675ad55cbeccd834967fa50559` zentix_explosions-4.0.0-dev+8b0c930819.jar
  sha256 `de914bf7c8f95438dcd3148f6ce9221e09ddd4e2b271c68bd89303c58f68601e` zentix_fires-4.0.0-dev+8b0c930819.jar
