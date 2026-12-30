# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+85ea0e9ba1.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 85ea0e9b. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `9e14a98f8e18e7c4f43fb58dbb7440e496d68e5558e57bc761faa7ac6cbaa09e` incoming-4.0.0-dev+85ea0e9ba1.jar
  sha256 `29a297c2b0c15d534128cec2762b7391d77cd54291dc847bc4cf4833e3677fd5` zentix_explosions-4.0.0-dev+85ea0e9ba1.jar
  sha256 `4bfc5f2d6b1040e935d4ad12256fb989a0966475b537f5f73060774d6ff03c29` zentix_fires-4.0.0-dev+85ea0e9ba1.jar
