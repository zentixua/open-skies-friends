# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+a1c5b7a355.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` a1c5b7a3. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `9b1d6a46cf91ae114b2780e5a25b511f019a0cde549f20bf881954a9c1e8ebb0` incoming-4.0.0-dev+a1c5b7a355.jar
  sha256 `920105b21b6b82d18c93c41b89a9d225a94d8ca2d79ef85089257cec900eff81` zentix_explosions-4.0.0-dev+a1c5b7a355.jar
  sha256 `2c129c279ee99237255bdcab5e032d19825a03cc36d119107958927271d0ca94` zentix_fires-4.0.0-dev+a1c5b7a355.jar

Almighty (test build of 1.0.0, handed over before its release; the file keeps the name of alpha.6 so that it replaces it):
sha256 `3b7989a378ae2700403f69d9f9abec1c3776dde1f6a737fa76f492ea6d7d74ca` almighty-1.0.0-alpha.6+1.21.1-neoforge.jar
