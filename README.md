# Player Locator Plus (client-side, Fabric 26.3)

A restyle of the vanilla locator bar: markers sit on your experience bar, and holding Tab shows each player's head and name.

![Screenshot of the player locator](screenshot1.png)

This fork of [timas130/PlayerLocatorPlus](https://github.com/timas130/PlayerLocatorPlus) runs entirely on the client. Servers and players joining your world do not need it.

It shows only what the server sends for the vanilla locator bar, so the `locator_bar` gamerule must be on. Who is hidden (crouching, invisible, pumpkin, heads) is decided by the game, as in vanilla.

Download the jar from the Releases page. It requires Fabric Loader, Fabric API and Cloth Config. Mod Menu is optional.

## Configuration

`config/player-locator-plus.toml`, or the settings screen through Mod Menu.

- `visible`, `visibleEmpty`, `alwaysVisibleInSpectator`
- `fadeMarkers`, `fadeStart`, `fadeEnd`, `fadeEndOpacity`
- `shrinkMarkers`, `shrinkStart`, `shrinkEnd`
- `showHeight`, `alwaysShowHeads`, `showHeadsOnTab`, `showNamesOnTab`
- `colorMode`: `UUID` (default), `TEAM_COLOR` or `CONSTANT` (uses `constantColor`)

## License

GNU General Public License Version 3 or later.
