# EMSkyblock

A legit Hypixel SkyBlock mod for Minecraft on Fabric, bringing the features of several SkyBlock mods together in one.

EMSkyblock is in early development and has no features yet.

## Supported versions

EMSkyblock supports the two newest Minecraft 26.x releases, currently **26.2** and **26.3**, with one jar per version. When a new 26.x release comes out, it replaces the oldest one.

Requirements: [Fabric Loader](https://fabricmc.net/) 0.19.3 or newer, [Fabric API](https://modrinth.com/mod/fabric-api) and Java 25.

## Opening the settings

- Press **Right Shift** (change it under Options → Controls → Key Binds → EMSkyblock, or in the settings' Keybinds page).
- Or type `/emskyblock` (short: `/emsb`).

`/emsb info` shows where EMSkyblock thinks you are (SkyBlock or not, the island, area, purse and bits) and what the item in your hand is and costs.

## Item rarity

SkyBlock items get their rarity's color: an outline, a see-through background, both, a rounded background or a gradient. You can also set the opacity, and choose whether it shows in inventories, the hotbar and the storage overlay, in the Item Rarity card.

## Storage overlay

Open `/storage`, an ender chest page or a backpack and every page shows on one screen, NEU style. The open page works like the normal chest, clicking another page opens it, and the search lights up matching items. Pages you haven't opened yet show up once you open them, and are remembered per profile. It can be turned off, and its columns changed, in the Storage Overlay card.

## HUD

Features with HUD elements can be moved, resized and faded in the **HUD Layout** editor: open it from its card in the settings, with `/emsb hud`, or with a key you set. Drag to move, hold Ctrl to snap, use the corner handle or the Size slider to resize, and Save.

## Online data

Once you join SkyBlock, EMSkyblock downloads:

- the [NEU item repo](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO) (item names, lore and recipes) into `config/emskyblock/neu-repo`, again only when it changes;
- bazaar prices from Hypixel's public API, and lowest BIN prices from [Coflnet](https://sky.coflnet.com) (or lb.tricked.dev if that's down), every five minutes while you play SkyBlock.

No account data is sent anywhere.

## Building

Build with Java 25:

```
./gradlew build -PmcVersion=26.3
```

This writes `build/libs/EMSkyblock-26.3.jar`. Use `-PmcVersion=26.2` for the 26.2 jar.

Dev checks: `./gradlew runClient -PmcVersion=26.3 -PemskyblockChecks=true` creates a test world in the background, checks the mod against the real game and quits. The log ends with `EMSkyblock checks: <passed> passed, <failed> failed`. `-PemskyblockUiSnapshot=true` screenshots the menus into `run/<mc>-ui/screenshots` instead. Add `-PemskyblockWithEmutils=<path to an EMUtils jar>` to the dev checks to run them with EMUtils installed, to catch clashes between the two mods.

## License

Apache License 2.0, see [LICENSE](LICENSE) and [NOTICE](NOTICE).
