# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+b8c5a38b53.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` b8c5a38b. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `1dbbfd066d10d0b91f1fc1ec15732b2677bd04ef922d509a19693c65b6171a64` incoming-4.0.0-dev+b8c5a38b53.jar
  sha256 `8d2a12ccc7626e6fc8e244c02818deabe61ccac14f0da315ce5e757a14eb1fa5` zentix_explosions-4.0.0-dev+b8c5a38b53.jar
  sha256 `77acbe23c39455f1b689e204b165e9d46078a0e99ad4b41255e3aeafa26f499f` zentix_fires-4.0.0-dev+b8c5a38b53.jar
