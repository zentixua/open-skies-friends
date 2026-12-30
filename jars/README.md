# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+a7b740cabd.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` a7b740ca. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `c4842cc4fc876e9fab9611a39adc250295d7c44178f42200e118c21f7d318aa9` incoming-4.0.0-dev+a7b740cabd.jar
  sha256 `9ef489c4e1ffc596aa207bcea8c718b84ba4f0d5917b90bc7f1a61384326b4ac` zentix_explosions-4.0.0-dev+a7b740cabd.jar
  sha256 `9ffc5b3ee714795efa31ac2b7fb2196153c40566f22aef880b122f916be2981d` zentix_fires-4.0.0-dev+a7b740cabd.jar
