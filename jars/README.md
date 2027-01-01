# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+f29853adfc.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` f29853ad. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `a9ee40fb9365ad956796c3d55ba7bc81f412434659b9471914db2ef2f6e3c1f7` incoming-4.0.0-dev+f29853adfc.jar
  sha256 `8d7c017bf915e5e012e873a07af920ce73362f52393f661f33ac0df6266f3eea` zentix_explosions-4.0.0-dev+f29853adfc.jar
  sha256 `6a23e79a7c2d85a2b42fab0a676e4e4cdebbbf496cf7e2ca2b80a74c210178e3` zentix_fires-4.0.0-dev+f29853adfc.jar

Almighty (test build of 1.0.0, handed over before its release; the file keeps the name of alpha.6 so that it replaces it):
sha256 `52d4b212dc501bcd1912b03b1246a27e046b23963dc8eae0a06bb96a780b66dc` almighty-1.0.0-alpha.6+1.21.1-neoforge.jar
