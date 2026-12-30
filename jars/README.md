# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+a6346728ae.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` a6346728. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `cc985efbe96d83d98d6422b6ba13cedcb50b66a8fee6a9a788fa823e3635d35b` incoming-4.0.0-dev+a6346728ae.jar
  sha256 `6b5063924e7527b6c8114606b21474601c05030bbb93c9ea730041a5c1331912` zentix_explosions-4.0.0-dev+a6346728ae.jar
  sha256 `59eb5eca0880089760ddde38649c31656b4df477731afcce6633cef0b4c81b3f` zentix_fires-4.0.0-dev+a6346728ae.jar
