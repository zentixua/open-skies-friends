# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `almighty-1.0.0+1.21.1-neoforge-082f4b2.jar`: Almighty 1.0.0 for NeoForge 1.21.1 built from Almighty main at
  `082f4b2` (the server bridge and the optional client voice part), public release later. On the server and on
  players' clients. sha256 `ac9f4e77ca5a2d4d2761a01f266fb881cfda25f5472d2aac7cdf7de64a3758bd`.
- `incoming-3.14.3-dev+c6e600b9f1.jar`: Incoming test build for NeoForge 1.21.1 (3.14.2 with blast smoke, fire plumes
  and short quiet ear ringing tuned live as a stopgap, branch claude/project-thread-1vc4ki, not merged): played with friends, not released.
  Leaves when the next Incoming release replaces it. sha256 `982653bcfb2b9a1fdcc9e4176a92f31ccb78e7c6589311d5b74f053d51a7b375`.
- `osdiag-1.0.2.jar`: Open Skies Diagnostics 1.0.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `8cb73d9ec03dbe7973a2376ffb8622e891f68cb5dd9a482c3f51073349b7496a`.
