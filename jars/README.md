# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+b07c9ed6aa.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` b07c9ed6. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `222bc78806f209d35b8796827a00d8ab833f409853cd8e84f9a3694ff73abbac` incoming-4.0.0-dev+b07c9ed6aa.jar
  sha256 `ba9c23d90dee15e8b0d55512e55aa6b3c84149029d6189af19c13de54c4917aa` zentix_explosions-4.0.0-dev+b07c9ed6aa.jar
  sha256 `9b8673c7afff194efb461d0ddb8c140ec0751e166480a3dab7b769dd74676077` zentix_fires-4.0.0-dev+b07c9ed6aa.jar
