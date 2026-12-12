# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.0.2.jar`: Open Skies Diagnostics 1.0.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `8cb73d9ec03dbe7973a2376ffb8622e891f68cb5dd9a482c3f51073349b7496a`.
- `incoming-3.15.2-dev+54bc1aba0d.jar`: Incoming 3.15.2 test build (main `e6e8485`, CI jar of the tested tree), for playing
  with friends before the 3.15.2 release; replaced by the release file and deleted when 3.15.2 is out.
  sha256 `cebc24acc9007c40a4eaa0fa9c4949a47722bf80ddec1f2967d1be473799ee9c`.
