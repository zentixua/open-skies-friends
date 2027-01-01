# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+6a9d5ba057.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 6a9d5ba0. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `b57fd1656c1876139c1816e14df25347ca7cccc6dd8ea4297ef50ed7294c2691` incoming-4.0.0-dev+6a9d5ba057.jar
  sha256 `803428375f4377c54ac83ac8fe51775c91a4677a93659f5708bdf6e1b9e413ed` zentix_explosions-4.0.0-dev+6a9d5ba057.jar
  sha256 `cc752a1e8d8709773688d240ee3b6d85b0e3b789cf3509fc8727a65bea0f4e0f` zentix_fires-4.0.0-dev+6a9d5ba057.jar

Almighty (test build of 1.0.0, handed over before its release; the file keeps the name of alpha.6 so that it replaces it):
sha256 `52d4b212dc501bcd1912b03b1246a27e046b23963dc8eae0a06bb96a780b66dc` almighty-1.0.0-alpha.6+1.21.1-neoforge.jar
