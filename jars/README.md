# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+9cf2e753ea.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 9cf2e753. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `b11e4a20bd9fc806ff04023b7bb0d92237cbaeed1b1de016aa9ac4a45e896acb` incoming-4.0.0-dev+9cf2e753ea.jar
  sha256 `01438564110cec34fed27526d10e25d0b186d21b467330a377b0dc8a4c844b72` zentix_explosions-4.0.0-dev+9cf2e753ea.jar
  sha256 `9539dec4f7ea6a3d1605760ed454d34f43285214c9e783617310c764c6e7a855` zentix_fires-4.0.0-dev+9cf2e753ea.jar
