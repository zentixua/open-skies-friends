# Jars handed over before their public release

Artem's own mods sometimes reach the friends' pack before their public release (testing with friends first). Such a jar
is committed here, outside `pack/`, and its `pack/mods/*.pw.toml` downloads it from raw.githubusercontent.com by the
commit that added it. When the mod's public release is out, the `.pw.toml` switches to the release file and the jar
here is deleted.

- `almighty-1.0.0+1.21.1-neoforge.jar`: Almighty 1.0.0 for NeoForge 1.21.1, final build, public release later.
  sha256 `e5965cab3bb8f515f98d3126318f73ea1f3dc5291c492c69b1f5729361abb6de`.
- `incoming-3.14.3-dev+2af954e40a.jar`: Incoming 3.14.3 test build for NeoForge 1.21.1 (3.14.2 plus softer settled blast smoke, incoming#841),
  for Artem's check in game before the 3.14.3 release. sha256 `96d1baa87b8a854e698f8a67f7c71137a1ba7f1d6362598674ce85a073328899`.
