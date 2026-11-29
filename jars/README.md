# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `almighty-1.0.0+1.21.1-neoforge.jar`: Almighty 1.0.0 for NeoForge 1.21.1, final build, public release later.
  sha256 `e5965cab3bb8f515f98d3126318f73ea1f3dc5291c492c69b1f5729361abb6de`.
- `osdiag-1.0.0.jar`: Open Skies Diagnostics 1.0.0, the friends' pack's own debug recorder (source `diag/`, built
  with `cd diag && ./gradlew build`; README.md, "Отладка"). It has no public release: it stays here.
  sha256 `17bf76768986dbf3ef62a411e000a0a56ec944ef75bd187d0130f5b7c5a537c4`.
