# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `almighty-1.0.0+1.21.1-neoforge-c6a5e08.jar`: Almighty 1.0.0 for NeoForge 1.21.1 from the Almighty update archive
  almighty-1207-update (Almighty main `c6a5e08`; the server bridge and the optional client voice part), public release
  later. On the server and on players' clients. sha256 `ecab3b8e0e3d28fffa8655e53b7844c8ae1124ef63d192730fcaf24602abc3f1`.
- `incoming-3.15.0-rc.6+85f50b20d2.jar`: Incoming 3.15.0 test build for NeoForge 1.21.1, built from Incoming main at
  `85f50b2` (rc.5 plus #899, a nuclear clear keeps the ruin settlement, and #900, ruin settlement finishes on large
  dense zones): played with friends, not released. Leaves when Incoming 3.15.0 is released.
  sha256 `6c3a55e00af4649f3c0fa4010aed2507578f6b9714f7cbba660be2da999f04bd`.
- `osdiag-1.0.2.jar`: Open Skies Diagnostics 1.0.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `8cb73d9ec03dbe7973a2376ffb8622e891f68cb5dd9a482c3f51073349b7496a`.
