# Player Locator Plus (client-side, Fabric 26.3)

Track other players' locations on your experience bar like a compass!

![Screenshot of the player locator](screenshot1.png)

This fork of [timas130/PlayerLocatorPlus](https://github.com/timas130/PlayerLocatorPlus) runs entirely on the client. The server does not need it.

Download the jar from the Releases page. It requires Fabric Loader, Fabric API and Cloth Config. Mod Menu is optional.

## What you can see

- Players near you (loaded on your client) are shown from their exact position, with up/down arrows.
- Farther players come from the server's vanilla locator bar, so they appear only if the `locator_bar` gamerule is on.
- Players who crouch, are invisible, wear a carved pumpkin or wear a mob/player head are hidden.

## Configuration

`config/player-locator-plus.toml`, or the settings screen through Mod Menu.

- `maxDistance`: hide markers farther than this. Default `0` (unlimited)
- `sneakingHides`, `pumpkinHides`, `mobHeadsHide`, `invisibilityHides`: default `true`
- `visible`, `visibleEmpty`, `alwaysVisibleInSpectator`
- `fadeMarkers`, `fadeStart`, `fadeEnd`, `fadeEndOpacity`
- `shrinkMarkers`, `shrinkStart`, `shrinkEnd`
- `showHeight`, `alwaysShowHeads`, `showHeadsOnTab`, `showNamesOnTab`
- `colorMode`: `UUID` (default), `TEAM_COLOR` or `CONSTANT` (uses `constantColor`)
- `showVanillaWaypoints`: show distant players and waypoints. Default `true`

## License

GNU General Public License Version 3 or later.
