package net.emskyblock.client.gui.hub;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.hud.HudLayout;
import net.emskyblock.client.util.EMSkyblockTexts;
import net.minecraft.client.Minecraft;

/**
 * Every feature of the settings screen. SkyBlock features add their card here, in the {@link HubFeature.Group}
 * they belong to; a feature with settings adds a {@link HubCategory} and its rows to {@link HubSettingsRegistry}.
 */
public final class HubFeatureCatalog {
	private HubFeatureCatalog() {
	}

	public static List<HubFeature> all() {
		List<HubFeature> features = new ArrayList<>();
		EMSkyblockConfig config = EMSkyblockClient.config();
		features.add(new HubFeature(
			"rarity", HubCategory.RARITY, HubFeature.Group.GENERAL, EMSkyblockTexts.FEATURE_RARITY, EMSkyblockTexts.FEATURE_RARITY_DESC,
			HubFeature.Icon.GEM, new HubFeature.Toggle(config::rarityHighlight, config::setRarityHighlight), null, null, false,
			HubSettingsRegistry.resetAction(HubCategory.RARITY, () -> {
			})
		));
		features.add(new HubFeature(
			"prices", HubCategory.PRICES, HubFeature.Group.GENERAL, EMSkyblockTexts.FEATURE_PRICES, EMSkyblockTexts.FEATURE_PRICES_DESC,
			HubFeature.Icon.TAG, new HubFeature.Toggle(config::priceTooltips, config::setPriceTooltips), null, null, false,
			HubSettingsRegistry.resetAction(HubCategory.PRICES, () -> {
			})
		));
		features.add(new HubFeature(
			"estimated_value", HubCategory.ESTIMATED_VALUE, HubFeature.Group.GENERAL, EMSkyblockTexts.FEATURE_ESTIMATED_VALUE, EMSkyblockTexts.FEATURE_ESTIMATED_VALUE_DESC,
			HubFeature.Icon.STAR, new HubFeature.Toggle(config::estValueEnabled, config::setEstValueEnabled), null, null, false,
			HubSettingsRegistry.resetAction(HubCategory.ESTIMATED_VALUE, () -> {
			})
		));
		features.add(new HubFeature(
			"storage", HubCategory.STORAGE, HubFeature.Group.GENERAL, EMSkyblockTexts.FEATURE_STORAGE, EMSkyblockTexts.FEATURE_STORAGE_DESC,
			HubFeature.Icon.BOX, new HubFeature.Toggle(config::storageOverlay, config::setStorageOverlay), null, null, false,
			HubSettingsRegistry.resetAction(HubCategory.STORAGE, () -> {
			})
		));
		// The HUD Layout editor's card shows once a feature has a HUD element to place.
		if (!HudLayout.elements().isEmpty()) {
			features.add(new HubFeature(
				"hud_layout", null, HubFeature.Group.GENERAL, EMSkyblockTexts.FEATURE_HUD_LAYOUT, EMSkyblockTexts.FEATURE_HUD_LAYOUT_DESC,
				HubFeature.Icon.MONITOR, null, List.of(), () -> HudLayout.openEditor(Minecraft.getInstance()), true, null
			).keys(EMSkyblockTexts.KEY_OPEN_HUD_EDITOR));
		}
		// The menu settings: no card, the palette button in the header opens them.
		features.add(categoryFeature("menus", HubCategory.MENUS, HubFeature.Group.GENERAL, EMSkyblockTexts.UI_MENUS_TITLE, EMSkyblockTexts.UI_MENUS_DESC, HubFeature.Icon.PALETTE).hide());
		return features;
	}

	/** A feature whose sheet lists the rows of {@code category}, with a Reset button for them. */
	private static HubFeature categoryFeature(String id, HubCategory category, HubFeature.Group group, String titleKey, String descriptionKey, HubFeature.Icon icon) {
		return new HubFeature(id, category, group, titleKey, descriptionKey, icon, null, null, null, false, HubSettingsRegistry.resetAction(category, () -> {
		}));
	}

	public static String normalize(String value) {
		return value == null ? "" : value.toLowerCase(Locale.ROOT).trim();
	}
}
