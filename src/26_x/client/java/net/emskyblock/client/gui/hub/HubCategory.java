package net.emskyblock.client.gui.hub;

import net.emskyblock.client.util.EMSkyblockTexts;

/** A set of settings rows in {@link HubSettingsRegistry}, shown in a feature's sheet. */
public enum HubCategory {
	RARITY(EMSkyblockTexts.FEATURE_RARITY),
	PRICES(EMSkyblockTexts.FEATURE_PRICES),
	ESTIMATED_VALUE(EMSkyblockTexts.FEATURE_ESTIMATED_VALUE),
	STORAGE(EMSkyblockTexts.FEATURE_STORAGE),
	MENUS(EMSkyblockTexts.UI_MENUS_TITLE);

	private final String titleKey;

	HubCategory(String titleKey) {
		this.titleKey = titleKey;
	}

	public String titleKey() {
		return titleKey;
	}
}
