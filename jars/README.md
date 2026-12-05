# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `almighty-1.0.0+1.21.1-neoforge-082f4b2.jar`: Almighty 1.0.0 for NeoForge 1.21.1 built from Almighty main at
  `082f4b2` (the server bridge and the optional client voice part), public release later. On the server and on
  players' clients. sha256 `ac9f4e77ca5a2d4d2761a01f266fb881cfda25f5472d2aac7cdf7de64a3758bd`.
- `incoming-3.15.0-rc.3+d9319a8274.jar`: Incoming 3.15.0 test build for NeoForge 1.21.1, built from Incoming main at
  `d9319a827` (3.15.0 with the release audit fixes): play-tested on the friends' server, not released.
  Leaves when Incoming 3.15.0 is released. sha256 `10ebd0dde731f6653b3895e0e3df22da6a30d589d122aa0c1b3057e01ee3b9e5`.
- `osdiag-1.0.2.jar`: Open Skies Diagnostics 1.0.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `8cb73d9ec03dbe7973a2376ffb8622e891f68cb5dd9a482c3f51073349b7496a`.
