# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.0.2.jar`: Open Skies Diagnostics 1.0.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `8cb73d9ec03dbe7973a2376ffb8622e891f68cb5dd9a482c3f51073349b7496a`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+28bb699dff.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 28bb699d. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `dd4b73facf772974b232b692854b5896c0c3f9257940abb4b64a0f7f9b03d0ad` incoming-4.0.0-dev+28bb699dff.jar
  sha256 `48c69a90c914a6570f4b85597bd855556a21f9957a64994f9a85167cf35fd13a` zentix_explosions-4.0.0-dev+28bb699dff.jar
  sha256 `6dbe8e740ea6ce647c8d733211617ebb597e0e8086a1cb53e03bae9af95017a3` zentix_fires-4.0.0-dev+28bb699dff.jar
