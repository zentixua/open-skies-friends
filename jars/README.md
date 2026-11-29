# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `almighty-1.0.0+1.21.1-neoforge-tonight-33af2e4.jar`: Almighty 1.0.0 for NeoForge 1.21.1 built from Almighty main at
  `33af2e4` (player UI, chat formatting and the optional client voice part), public release later. On the server and
  on players' clients. sha256 `d8d486c717a207f2eeb736c82915bcdfe030e31e758119a4fbcef5c890f5bd13`.
- `incoming-3.14.3-dev+774d8c8c2a.jar`: Incoming test build for NeoForge 1.21.1 (3.14.2 with blast smoke switched off or
  thinned as a stopgap, incoming#842, which is not merged): played with friends, not released. Leaves when the next
  Incoming release replaces it. sha256 `9a044064666b3f792c99d8be27279f98ed2689b071da2bf1956eea216ad5ae6c`.
- `incoming-3.14.3-dev+dd05ba8530.jar`: Incoming test build for NeoForge 1.21.1 (light strike smoke and short, quiet ear
  ringing, incoming branch `claude/project-thread-062lhe`, which is not merged): played with friends, not released. Leaves
  when the next Incoming release replaces it. sha256 `af2225ea68fc3f7d07586425d744d0501c768d2c0b161ec1c074cbe05fec9c16`.
- `osdiag-1.0.1.jar`: Open Skies Diagnostics 1.0.1, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `7de32d72f6e658fbde4898c40dabe1299587ce5cf7f17cd615284f0026c6d8d9`.
