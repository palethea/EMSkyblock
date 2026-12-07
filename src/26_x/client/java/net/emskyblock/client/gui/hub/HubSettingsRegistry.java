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
import net.emskyblock.client.gui.ui.UiMotion;
import net.emskyblock.client.skyblock.item.RarityHighlight;
import net.emskyblock.client.skyblock.price.Prices;
import net.emskyblock.client.skyblock.storage.StorageOverlay;
import net.emskyblock.client.util.EMSkyblockTexts;
import net.minecraft.network.chat.Component;

/** The settings rows of each {@link HubCategory}, and how to reset them. */
public final class HubSettingsRegistry {
	private static final Map<HubCategory, Function<Runnable, List<HubSettingRow>>> ROWS = new EnumMap<>(HubCategory.class);
	private static final List<Integer> ACCENT_PRESETS = List.of(
		0xFF16A058, 0xFF12877F, 0xFF2F6FD6, 0xFF5B5BD6, 0xFF7B4FD0, 0xFFC23D7A, 0xFFD0453A, 0xFFC77700
	);

	static {
		ROWS.put(HubCategory.RARITY, HubSettingsRegistry::rarityRows);
		ROWS.put(HubCategory.PRICES, HubSettingsRegistry::priceRows);
		ROWS.put(HubCategory.ESTIMATED_VALUE, HubSettingsRegistry::estimatedValueRows);
		ROWS.put(HubCategory.STORAGE, HubSettingsRegistry::storageRows);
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
				case RARITY -> config.resetRarity();
				case PRICES -> config.resetPrices();
				case ESTIMATED_VALUE -> config.resetEstimatedValue();
				case STORAGE -> config.resetStorage();
				case MENUS -> config.resetMenuSettings();
			}
			refresh.run();
		};
	}

	private static EMSkyblockConfig config() {
		return EMSkyblockClient.config();
	}

	private static List<HubSettingRow> rarityRows(Runnable refresh) {
		EMSkyblockConfig config = config();
		List<HubSettingRow> rows = new ArrayList<>();
		rows.add(HubSettingRow.Cycle.ofEnum(EMSkyblockTexts.OPTION_RARITY_STYLE, config::rarityStyle, config::setRarityStyle, RarityHighlight.Style.class, style -> Component.translatable(style.labelKey())));
		rows.add(new HubSettingRow.Slider(EMSkyblockTexts.OPTION_RARITY_OPACITY, EMSkyblockTexts.SUFFIX_PERCENT, 10, 100, config::rarityOpacity, config::setRarityOpacity));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_RARITY_INVENTORIES, config::rarityInInventories, config::setRarityInInventories));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_RARITY_HOTBAR, config::rarityInHotbar, config::setRarityInHotbar));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_RARITY_STORAGE, config::rarityInStorage, config::setRarityInStorage));
		return rows;
	}

	private static List<HubSettingRow> priceRows(Runnable refresh) {
		EMSkyblockConfig config = config();
		List<HubSettingRow> rows = new ArrayList<>();
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_PRICES_BAZAAR, config::priceBazaar, config::setPriceBazaar));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_PRICES_AUCTION, config::priceAuction, config::setPriceAuction));
		rows.add(HubSettingRow.Cycle.ofEnum(EMSkyblockTexts.OPTION_PRICES_AVG_BIN, config::priceAvgBin, config::setPriceAvgBin, Prices.AvgBinMode.class, mode -> Component.translatable(mode.labelKey())));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_PRICES_ESTIMATED, config::priceEstimatedValue, config::setPriceEstimatedValue));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_PRICES_COMPACT, config::priceCompact, config::setPriceCompact));
		return rows;
	}

	private static List<HubSettingRow> estimatedValueRows(Runnable refresh) {
		EMSkyblockConfig config = config();
		List<HubSettingRow> rows = new ArrayList<>();
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_EST_BREAKDOWN, config::estValueBreakdown, config::setEstValueBreakdown));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_EST_CONTAINER, config::estValueContainer, config::setEstValueContainer));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_EST_CHEST_PROFIT, config::estValueChestProfit, config::setEstValueChestProfit));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_EST_TRADE, config::estValueTrade, config::setEstValueTrade));
		rows.add(new HubSettingRow.Toggle(EMSkyblockTexts.OPTION_EST_IGNORE_COSMETICS, config::estValueIgnoreCosmetics, config::setEstValueIgnoreCosmetics));
		return rows;
	}

	private static List<HubSettingRow> storageRows(Runnable refresh) {
		EMSkyblockConfig config = config();
		List<HubSettingRow> rows = new ArrayList<>();
		rows.add(HubSettingRow.Cycle.ofNames(EMSkyblockTexts.OPTION_STORAGE_COLUMNS, config::storageColumns, config::setStorageColumns, new String[] {"Auto", "1", "2", "3", "4"}));
		rows.add(HubSettingRow.Cycle.ofEnum(EMSkyblockTexts.OPTION_STORAGE_LAYOUT, config::storageLayout, config::setStorageLayout, StorageOverlay.InventoryLayout.class, layout -> Component.translatable(layout.labelKey())));
		rows.add(HubSettingRow.Cycle.ofEnum(EMSkyblockTexts.OPTION_STORAGE_SPLIT, config::storageSplit, config::setStorageSplit, StorageOverlay.SplitMode.class, mode -> Component.translatable(mode.labelKey())));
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
