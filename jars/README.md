# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+fe37638b6a.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` fe37638b. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `502830773e7e457f1474e0c7f90a59f5a2a0c3e5f3da0d9e957f6327c18d1f4f` incoming-4.0.0-dev+fe37638b6a.jar
  sha256 `8f540905d812019bb9841400a36d7430483a1608e1111832e9b4a41a0bc5472d` zentix_explosions-4.0.0-dev+fe37638b6a.jar
  sha256 `970168cf373ed4d2083ca8bececa32e9cf9eabb9f3e91c374c325a609e4ba8db` zentix_fires-4.0.0-dev+fe37638b6a.jar
