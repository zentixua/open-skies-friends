# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `osdiag-1.1.2.jar`: Open Skies Diagnostics 1.1.2, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `06c125143cbf7ccb4d556e019a8d9b283f0decabd30a690537b96a4f59965310`.
- `incoming-`, `zentix_explosions-` and `zentix_fires-4.0.0-dev+90193c94dc.jar`: Incoming 4.0.0 before its release and the
  explosions and fires mods over the same libraries, built from incoming `main` 90193c94. All three come from one commit.
  Pinned in the pack: the automatic update must not bring Incoming 3.15.2 back. When 4.0.0 is out, `incoming.pw.toml`
  goes to the release file without the pin.
  sha256 `da9dce4b85ae3365b22c9054e5e3568a2d42a04f0415c67ce209361d6b507418` incoming-4.0.0-dev+90193c94dc.jar
  sha256 `79f42ac2873246737324070e09f9e65c8bfadf559f15746f461f6d5660bca115` zentix_explosions-4.0.0-dev+90193c94dc.jar
  sha256 `01781829fedf261dec6aff8d18451e534b2bad4e1fc15c8d1115d6c0ea96a87e` zentix_fires-4.0.0-dev+90193c94dc.jar
