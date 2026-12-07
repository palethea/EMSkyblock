package net.emskyblock.client.gui.hub;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.gui.ui.UiFontFamily;
import net.emskyblock.client.hud.HudLayout;
import net.emskyblock.client.gui.ui.UiMotion;
import net.emskyblock.client.util.EMSkyblockTexts;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** The settings rows of each {@link HubCategory}, and how to reset them. */
public final class HubSettingsRegistry {
	private static final Map<HubCategory, Function<Runnable, List<HubSettingRow>>> ROWS = new EnumMap<>(HubCategory.class);
	private static final List<Integer> ACCENT_PRESETS = List.of(
		0xFF16A058, 0xFF12877F, 0xFF2F6FD6, 0xFF5B5BD6, 0xFF7B4FD0, 0xFFC23D7A, 0xFFD0453A, 0xFFC77700
	);

	static {
		ROWS.put(HubCategory.INFO_HUD, HubSettingsRegistry::infoHudRows);
		ROWS.put(HubCategory.MENUS, HubSettingsRegistry::menuRows);
	}

	private HubSettingsRegistry() {
	}

	/** The rows of {@code category}; {@code refresh} asks the sheet to load them again, when they change shape. */
	public static List<HubSettingRow> rows(HubCategory category, Runnable refresh) {
		Function<Runnable, List<HubSettingRow>> rows = ROWS.get(category);
		return rows == null ? List.of() : rows.apply(refresh);
	}

	/** Puts the settings of {@code category} back to their defaults, then runs {@code refresh}. */
	public static Runnable resetAction(HubCategory category, Runnable refresh) {
		return () -> {
			EMSkyblockConfig config = config();
			switch (category) {
				case INFO_HUD -> config.resetInfoHud();
				case MENUS -> config.resetMenuSettings();
			}
			refresh.run();
		};
	}

	private static EMSkyblockConfig config() {
		return EMSkyblockClient.config();
	}

	/** Which lines the SkyBlock Info HUD element shows. */
	private static List<HubSettingRow> infoHudRows(Runnable refresh) {
		EMSkyblockConfig config = config();
		List<HubSettingRow> rows = new ArrayList<>();
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_INFO_ISLAND, config::infoHudIsland, config::setInfoHudIsland));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_INFO_AREA, config::infoHudArea, config::setInfoHudArea));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_INFO_PURSE, config::infoHudPurse, config::setInfoHudPurse));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_INFO_BITS, config::infoHudBits, config::setInfoHudBits));
		rows.add(new HubSettingRow.Action(Component.translatable(EMSkyblockTexts.FEATURE_HUD_LAYOUT), () -> HudLayout.openEditor(Minecraft.getInstance()), true));
		return rows;
	}

	/** How the menus look: theme, accent, fonts, layout and effects. */
	private static List<HubSettingRow> menuRows(Runnable refresh) {
		EMSkyblockConfig config = config();
		List<HubSettingRow> rows = new ArrayList<>();
		List<Boolean> themes = List.of(Boolean.TRUE, Boolean.FALSE);
		rows.add(new HubSettingRow.Section(EMSkyblockTexts.UI_MENUS_SECTION_COLORS));
		rows.add(new HubSettingRow.Cycle<>(
			EMSkyblockTexts.UI_MENUS_THEME,
			config::settingsUiDark,
			config::setSettingsUiDark,
			() -> !config.settingsUiDark(),
			() -> Component.translatable(config.settingsUiDark() ? EMSkyblockTexts.UI_MENUS_THEME_DARK : EMSkyblockTexts.UI_MENUS_THEME_LIGHT),
			themes,
			dark -> Component.translatable(dark ? EMSkyblockTexts.UI_MENUS_THEME_DARK : EMSkyblockTexts.UI_MENUS_THEME_LIGHT)
		));
		rows.add(new HubSettingRow.Swatches(EMSkyblockTexts.UI_MENUS_ACCENT, ACCENT_PRESETS, config::uiAccent, config::setUiAccent, () -> true));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.UI_MENUS_HIGH_CONTRAST, config::uiHighContrast, config::setUiHighContrast));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.UI_MENUS_CATEGORY_COLORS, config::uiCategoryColors, config::setUiCategoryColors));

		rows.add(new HubSettingRow.Section(EMSkyblockTexts.UI_MENUS_SECTION_FONTS));
		rows.add(HubSettingRow.Cycle.ofEnum(EMSkyblockTexts.UI_MENUS_FONT, config::uiFont, config::setUiFont, UiFontFamily.class, family -> Component.literal(family.displayName())));
		rows.add(new HubSettingRow.Slider(EMSkyblockTexts.UI_MENUS_TEXT_SIZE, EMSkyblockTexts.SUFFIX_PERCENT, EMSkyblockConfig.UI_TEXT_SIZE_MIN, EMSkyblockConfig.UI_TEXT_SIZE_MAX, config::uiTextSize, config::setUiTextSize));

		rows.add(new HubSettingRow.Section(EMSkyblockTexts.UI_MENUS_SECTION_LAYOUT));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.UI_MENUS_COMPACT_CARDS, config::uiCompactCards, config::setUiCompactCards));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.UI_MENUS_REMEMBER_POSITION, config::uiRememberPosition, config::setUiRememberPosition));
		rows.add(new HubSettingRow.Slider(EMSkyblockTexts.UI_MENUS_ROUNDNESS, EMSkyblockTexts.SUFFIX_PERCENT, 0, 100, config::uiCornerRoundness, config::setUiCornerRoundness));
		rows.add(new HubSettingRow.Slider(EMSkyblockTexts.UI_MENUS_PANEL_OPACITY, EMSkyblockTexts.SUFFIX_PERCENT, EMSkyblockConfig.UI_PANEL_OPACITY_MIN, 100, config::uiPanelOpacity, config::setUiPanelOpacity));

		rows.add(new HubSettingRow.Section(EMSkyblockTexts.UI_MENUS_SECTION_EFFECTS));
		rows.add(HubSettingRow.Cycle.ofEnum(EMSkyblockTexts.UI_MENUS_MOTION, config::uiMotion, config::setUiMotion, UiMotion.class, motion -> Component.translatable(EMSkyblockTexts.UI_MENUS_MOTION + "." + motion.name().toLowerCase(Locale.ROOT))));
		rows.add(new HubSettingRow.Slider(EMSkyblockTexts.UI_MENUS_BLUR, EMSkyblockTexts.SUFFIX_PERCENT, 0, 100, config::uiBackgroundBlur, config::setUiBackgroundBlur));
		rows.add(new HubSettingRow.Slider(EMSkyblockTexts.UI_MENUS_DIM, EMSkyblockTexts.SUFFIX_PERCENT, 0, 100, config::uiBackgroundDim, config::setUiBackgroundDim));
		return rows;
	}
}
