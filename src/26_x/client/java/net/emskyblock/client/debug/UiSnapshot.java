package net.emskyblock.client.debug;

import java.util.Locale;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.gui.settings.KeybindsScreen;
import net.emskyblock.client.gui.settings.SettingsScreen;
import net.emskyblock.client.hud.HudLayout;
import net.emskyblock.client.hud.editor.HudEditorScreen;
import net.emskyblock.client.versioned.VersionedScreens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * Dev-only UI snapshots ({@code -PemskyblockUiSnapshot=true}): opens the settings screen and its menus once
 * the game has loaded, saves a screenshot of each into the run's {@code screenshots} folder, and quits. Lets
 * a change to the menus be looked at without anyone opening the game.
 */
public final class UiSnapshot {
	private static final boolean ACTIVE = Boolean.getBoolean("emskyblock.uiSnapshot");
	/** Ticks a screen gets to finish its open animation before it's photographed. */
	private static final int SETTLE_TICKS = 20;

	private static int step;
	private static int stepTicks;
	private static int loadedTicks;

	private UiSnapshot() {
	}

	public static boolean active() {
		return ACTIVE;
	}

	/** Call every client tick. */
	public static void tick(Minecraft client) {
		if (!ACTIVE) {
			return;
		}
		BackgroundLaunch.tick(client);
		if (client.gui.overlay() != null || VersionedScreens.screen(client) == null) {
			return;
		}
		// Gives the title screen and the settings warm-up a moment after loading.
		if (loadedTicks < 40) {
			loadedTicks++;
			return;
		}
		stepTicks++;
		switch (step) {
			case 0 -> {
				client.gui.setScreen(new SettingsScreen(VersionedScreens.screen(client)));
				next();
			}
			case 1 -> capture(client, "settings, empty");
			case 2 -> {
				settings(client).openSheet("menus");
				next();
			}
			case 3 -> capture(client, "menu settings, colors");
			case 4 -> {
				settings(client).selectSheetSectionForSnapshot(1);
				next();
			}
			case 5 -> capture(client, "menu settings, fonts");
			case 6 -> {
				settings(client).searchFor("");
				EMSkyblockClient.config().setSettingsUiDark(false);
				next();
			}
			case 7 -> capture(client, "settings, light");
			case 8 -> {
				EMSkyblockClient.config().setSettingsUiDark(true);
				settings(client).searchFor("dungeon");
				next();
			}
			case 9 -> capture(client, "settings, search with no results");
			case 10 -> {
				client.gui.setScreen(new KeybindsScreen(settings(client)));
				next();
			}
			case 11 -> capture(client, "keybinds");
			case 12 -> {
				client.gui.setScreen(null);
				HudLayout.openEditor(client);
				next();
			}
			case 13 -> capture(client, "hud layout editor");
			case 14 -> {
				if (VersionedScreens.screen(client) instanceof HudEditorScreen editor) {
					editor.selectFirstForSnapshot();
				}
				next();
			}
			case 15 -> capture(client, "hud layout editor, element selected");
			case 16 -> {
				if (VersionedScreens.screen(client) != null) {
					VersionedScreens.screen(client).onClose();
				}
				next();
			}
			default -> {
				EMSkyblockClient.LOGGER.info("EMSkyblock UI snapshots done.");
				client.stop();
			}
		}
	}

	private static SettingsScreen settings(Minecraft client) {
		if (VersionedScreens.screen(client) instanceof SettingsScreen settings) {
			return settings;
		}
		throw new IllegalStateException("The settings screen isn't open for the UI snapshots");
	}

	private static void next() {
		step++;
		stepTicks = 0;
	}

	private static void capture(Minecraft client, String label) {
		if (stepTicks < SETTLE_TICKS) {
			return;
		}
		String slug = label.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
		String name = String.format(Locale.ROOT, "%03d-%s.png", step, slug);
		EMSkyblockClient.LOGGER.info("EMSkyblock UI snapshot: {} ({})", label, name);
		Screenshot.grab(client.gameDirectory, name, client.gameRenderer.mainRenderTarget(), 1, message -> {
		});
		next();
	}
}
