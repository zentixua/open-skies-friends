# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.0.2.jar`: Open Skies Diagnostics 1.0.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `8cb73d9ec03dbe7973a2376ffb8622e891f68cb5dd9a482c3f51073349b7496a`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+5e6b1c7a86.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 5e6b1c7a. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `e849c343459833d0030a0ca35fc000e4a36c905650b5a8cd6881712bab009e4b` incoming-4.0.0-dev+5e6b1c7a86.jar
  sha256 `39365b8b49b5010b9011456f6cd288f32a66e4b268d59f89acb4a546dc7779fe` zentix_explosions-4.0.0-dev+5e6b1c7a86.jar
  sha256 `93aa21f9cba1e0a412197bc730c46d62f47677621ec84769eed85a677ea54eb4` zentix_fires-4.0.0-dev+5e6b1c7a86.jar
