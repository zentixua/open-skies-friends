# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+0f456f3999.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 0f456f39. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `5bc1f183ade230be46c1d5d289bf62518b9dd9f3905f4c2d8c15901418c84daf` incoming-4.0.0-dev+0f456f3999.jar
  sha256 `b990c876fdc91d28c5dcd25b90daacc3c5f58f18282b680dce4db60c455fe7e6` zentix_explosions-4.0.0-dev+0f456f3999.jar
  sha256 `413a11240e52eb9c74a34d40e7d374e5a68bc7856585036bb1fa07dfed22ab65` zentix_fires-4.0.0-dev+0f456f3999.jar
