# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+cf323664dd.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` cf323664. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `ef154267232e58f98c0404391af37a79c164040168a0d30baee25ac9b11f6bbf` incoming-4.0.0-dev+cf323664dd.jar
  sha256 `61066f124565f95b01cd3c20ec9388f8b7d9cedc432260a2428f00a4a2822e0e` zentix_explosions-4.0.0-dev+cf323664dd.jar
  sha256 `f5125a3a0a3c7761b755bb614fe41e7fa4eac02342a2c8cb04c6891ec32cd1c2` zentix_fires-4.0.0-dev+cf323664dd.jar
