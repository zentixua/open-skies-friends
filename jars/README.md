# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `almighty-1.0.0+1.21.1-neoforge-tonight-cc1e49d.jar`: Almighty 1.0.0 for NeoForge 1.21.1 built from Almighty main at
  `cc1e49d` (player UI and the optional client voice part), public release later. On the server and on players'
  clients. sha256 `caa99fb31e10abe24c6c79989ef7029c6fa018d026bdf0916ed66da7c2c9513b`.
- `osdiag-1.0.1.jar`: Open Skies Diagnostics 1.0.1, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `7de32d72f6e658fbde4898c40dabe1299587ce5cf7f17cd615284f0026c6d8d9`.
