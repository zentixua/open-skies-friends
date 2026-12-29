# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.0.2.jar`: Open Skies Diagnostics 1.0.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `8cb73d9ec03dbe7973a2376ffb8622e891f68cb5dd9a482c3f51073349b7496a`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+69afb29b38.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 69afb29b. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `b026834ba5f11ea8bc1494ac644c7201d9da35ee71496a747685e85a51b9c0e7` incoming-4.0.0-dev+69afb29b38.jar
  sha256 `b29f4761807ecf87a85a7ab076db728789b4f3370de1e66e1441e7167861969a` zentix_explosions-4.0.0-dev+69afb29b38.jar
  sha256 `e30e60adef134d3e364f88014886484cc70d57c480e8353ba3789a67bb7ad612` zentix_fires-4.0.0-dev+69afb29b38.jar
