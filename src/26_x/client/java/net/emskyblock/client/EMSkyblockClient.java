package net.emskyblock.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.emskyblock.client.command.EMSkyblockCommand;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.debug.DevChecks;
import net.emskyblock.client.debug.UiSnapshot;
import net.emskyblock.client.gui.settings.SettingsScreen;
import net.emskyblock.client.gui.settings.SettingsWarmup;
import net.emskyblock.client.gui.ui.UiClosingScreens;
import net.emskyblock.client.hud.HudChecks;
import net.emskyblock.client.hud.HudLayout;
import net.emskyblock.client.skyblock.SkyblockChecks;
import net.emskyblock.client.skyblock.SkyblockEvents;
import net.emskyblock.client.skyblock.item.ItemChecks;
import net.emskyblock.client.skyblock.item.RarityChecks;
import net.emskyblock.client.skyblock.price.PriceChecks;
import net.emskyblock.client.skyblock.price.PriceTooltip;
import net.emskyblock.client.skyblock.price.Prices;
import net.emskyblock.client.skyblock.repo.NeuRepo;
import net.emskyblock.client.skyblock.storage.StorageChecks;
import net.emskyblock.client.skyblock.storage.StorageTracker;
import net.emskyblock.client.skyblock.SkyblockLocation;
import net.emskyblock.client.util.EMSkyblockTexts;
import net.emskyblock.client.versioned.VersionedFabric;
import net.emskyblock.client.versioned.VersionedInput;
import net.emskyblock.client.versioned.VersionedScreens;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** EMSkyblock's client entrypoint. */
public final class EMSkyblockClient implements ClientModInitializer {
	public static final String MOD_ID = "emskyblock";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static @Nullable EMSkyblockConfig config;
	private static @Nullable KeyMapping openSettingsKey;
	private static @Nullable KeyMapping openHudEditorKey;

	/** The settings; null only before the mod has initialized. */
	public static EMSkyblockConfig config() {
		return config;
	}

	@Override
	public void onInitializeClient() {
		config = EMSkyblockConfig.load();
		registerKeyMappings();
		EMSkyblockCommand.register();
		SkyblockLocation.register();
		SkyblockChecks.register();
		Prices.register();
		PriceTooltip.register();
		PriceChecks.register();
		ItemChecks.register();
		RarityChecks.register();
		HudChecks.register();
		StorageTracker.register();
		StorageChecks.register();
		// The item repo is only needed in SkyBlock, so it's downloaded on first joining it, not on every game start.
		SkyblockEvents.JOIN.register(NeuRepo::start);
		UiClosingScreens.register();
		HudLayout.registerLayer();
		ClientTickEvents.END_CLIENT_TICK.register(EMSkyblockClient::tickClient);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> config.flush());
	}

	private static void registerKeyMappings() {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "general"));
		openSettingsKey = VersionedFabric.registerKeyMapping(new KeyMapping(
			EMSkyblockTexts.KEY_OPEN_SETTINGS,
			VersionedInput.keyboardType(),
			InputConstants.KEY_RSHIFT,
			category
		));
		openHudEditorKey = VersionedFabric.registerKeyMapping(new KeyMapping(
			EMSkyblockTexts.KEY_OPEN_HUD_EDITOR,
			VersionedInput.keyboardType(),
			InputConstants.UNKNOWN.getValue(),
			category
		));
	}

	private static void tickClient(Minecraft client) {
		config.flushIfDue();
		SkyblockLocation.tick(client);
		Prices.tick();
		StorageTracker.tick(client);
		SettingsWarmup.tick(client);
		EMSkyblockCommand.tick(client);
		UiSnapshot.tick(client);
		DevChecks.tick(client);
		while (openSettingsKey != null && openSettingsKey.consumeClick()) {
			openSettings(client);
		}
		while (openHudEditorKey != null && openHudEditorKey.consumeClick()) {
			HudLayout.openEditor(client);
		}
	}

	/** Opens the settings screen over whatever is open, unless it's already showing. */
	public static void openSettings(Minecraft client) {
		if (!(VersionedScreens.screen(client) instanceof SettingsScreen)) {
			client.gui.setScreen(new SettingsScreen(VersionedScreens.screen(client)));
		}
	}
}
