# Dot Arcade

<img src="docs/preview.gif" width="240" alt="Dot Arcade games running on the Glyph Matrix">

A game console on the back of your phone: 12 tilt-controlled games and 12 motion toys for the Glyph Matrix on **Nothing Phone (4a) Pro**.

Free, no ads, no tracking, no internet access. English and Polish.

## Play

1. Install the APK from [Releases](https://github.com/Daros134/dot-arcade/releases) and open Dot Arcade.
2. Pick a game and tap **Play on Glyph Matrix**.
3. Turn the phone over so the matrix faces you, and shake it.
4. After 3-2-1, tilt the phone to steer. Shake again for another round.
5. Tap **Stop** when you're done. Your usual Always-on Glyph Toy comes back.

**Games:** Meteors, Catcher, Snake, Maze, Chase, Bricks, Flutter, Tunnel, Echo, Safe, Hoops, Paint

**Toys:** Ball, Sand, Water, Collector, Dice, Spinner, Hourglass, Spirit level, Newton's cradle, Pet, Oracle, Fireworks

## Always-on toy

Pick a toy, tap **Use as Always-on toy**, then choose Dot Arcade in *Settings > Glyph Interface > Flip to Glyph > Always-on Glyph Toy*. The toy runs all the time, so it uses more battery. Games never run as the Always-on toy.

After updating the app, unlock the phone once so the system reconnects the toy.

## Compatibility

Nothing Phone (4a) Pro (13×13 matrix). Phone (3) is not supported yet: its matrix is 25×25.

## Build

Requirements: JDK 17 and the Android SDK (platform 35).

1. Download `glyph-matrix-sdk-2.0.aar` from Nothing's [GlyphMatrix Developer Kit](https://github.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit) and put it in `app/libs/`. Its licence does not allow redistribution, so it isn't in this repository.
2. Run `./gradlew assembleDebug`.

The games and toys (`Toy`, `Games`, `MoreGames`, `MoreToys`, `PixelText`) are plain Java without Android dependencies. The previews on the game tiles are recordings of a bot playing; run `tools/record_demos.sh` after changing a game, then `python3 tools/make_preview.py` to refresh the animation above.

## Licence

The code is under the [MIT licence](LICENSE). It does not cover Nothing's Glyph Matrix SDK, which has [its own licence](https://github.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit/blob/main/LICENSE.md) and forbids commercial use without Nothing's permission.

Dot Arcade is a hobby project and is not affiliated with Nothing Technology Limited.
