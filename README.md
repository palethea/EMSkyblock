# EMSkyblock

A legit Hypixel SkyBlock mod for Minecraft on Fabric, bringing the features of several SkyBlock mods together in one.

EMSkyblock is in early development and has no features yet.

## Supported versions

EMSkyblock supports the two newest Minecraft 26.x releases, currently **26.2** and **26.3**, with one jar per version. When a new 26.x release comes out, it replaces the oldest one.

Requirements: [Fabric Loader](https://fabricmc.net/) 0.19.3 or newer, [Fabric API](https://modrinth.com/mod/fabric-api) and Java 25.

## Opening the settings

- Press **Right Shift** (change it under Options → Controls → Key Binds → EMSkyblock, or in the settings' Keybinds page).
- Or type `/emskyblock` (short: `/emsb`).

## Building

Build with Java 25:

```
./gradlew build -PmcVersion=26.3
```

This writes `build/libs/EMSkyblock-26.3.jar`. Use `-PmcVersion=26.2` for the 26.2 jar.

## License

Apache License 2.0, see [LICENSE](LICENSE) and [NOTICE](NOTICE).
