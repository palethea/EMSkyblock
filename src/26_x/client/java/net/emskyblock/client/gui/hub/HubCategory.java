package net.emskyblock.client.gui.hub;

import net.emskyblock.client.util.EMSkyblockTexts;

/** A set of settings rows in {@link HubSettingsRegistry}, shown in a feature's sheet. */
public enum HubCategory {
	INFO_HUD(EMSkyblockTexts.HUD_INFO_TITLE),
	MENUS(EMSkyblockTexts.UI_MENUS_TITLE);

	private final String titleKey;

	HubCategory(String titleKey) {
		this.titleKey = titleKey;
	}

	public String titleKey() {
		return titleKey;
	}
}
