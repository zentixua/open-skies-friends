# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `almighty-1.0.0+1.21.1-neoforge-1f4da49.jar`: Almighty 1.0.0 for NeoForge 1.21.1 from the Almighty archive of
  almighty#618 (Almighty main `1f4da49`; the server bridge and the optional client voice part), public release later.
  On the server and on players' clients. sha256 `4044c334da10ca3d96d08785836866405365f7237d9550ff31bfc974f41e6719`.
- `incoming-3.15.0-rc.5+65f8c633fb.jar`: Incoming 3.15.0 test build for NeoForge 1.21.1, built from Incoming main at
  `65f8c633` (3.15.0 with the client frame-cost fixes #890 #891 #893 #897 #898 and the ICBM launch trail #896): played
  with friends, not released. Leaves when Incoming 3.15.0 is released.
  sha256 `65cf317fabdd6039e9dbcb8c203377c372ed4209b6b9c8526586c082ed373184`.
- `osdiag-1.0.2.jar`: Open Skies Diagnostics 1.0.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `8cb73d9ec03dbe7973a2376ffb8622e891f68cb5dd9a482c3f51073349b7496a`.
