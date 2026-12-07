package net.emskyblock.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.gui.ui.UiCodeFont;
import net.emskyblock.client.gui.ui.UiFontFamily;
import net.emskyblock.client.gui.ui.UiMotion;
import net.emskyblock.client.skyblock.item.RarityHighlight;
import net.emskyblock.client.skyblock.price.Prices;
import net.emskyblock.client.skyblock.storage.StorageOverlay;
import net.emskyblock.client.util.AtomicFiles;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/**
 * EMSkyblock's settings, saved as JSON in {@code config/emskyblock/config.json}. It is separate from EMUtils'
 * config: the two mods share the look of their menus, not their settings. Every field is nullable so a
 * file from an older version, missing newer settings, reads them as their defaults.
 */
public final class EMSkyblockConfig {
	public static final int UI_ACCENT_DEFAULT = 0xFF16A058;
	public static final int UI_CODE_SIZE_MIN = 80;
	public static final int UI_CODE_SIZE_MAX = 150;
	public static final int UI_TEXT_SIZE_MIN = 90;
	public static final int UI_TEXT_SIZE_MAX = 125;
	public static final int UI_PANEL_OPACITY_MIN = 50;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** How long the settings must stay unchanged before they're written, so dragging a slider writes once. */
	private static final long SAVE_DELAY_MILLIS = 1000L;

	private transient Path file;
	private transient boolean dirty;
	private transient long lastChangeMillis;

	// ---- menus ----------------------------------------------------------------------------------
	private Boolean settingsUiDark = Boolean.TRUE;
	private Integer uiAccent = UI_ACCENT_DEFAULT;
	private String uiFont = UiFontFamily.NUNITO.name();
	private String uiCodeFont = UiCodeFont.JETBRAINS_MONO.name();
	private Integer uiCodeSize = 100;
	private Integer uiTextSize = 100;
	private String uiMotion = UiMotion.NORMAL.name();
	private Integer uiBackgroundBlur = 100;
	private Integer uiBackgroundDim = 100;
	private Integer uiPanelOpacity = 100;
	private Integer uiCornerRoundness = 100;
	private Boolean uiCompactCards = Boolean.FALSE;
	private Boolean uiCategoryColors = Boolean.TRUE;
	private Boolean uiHighContrast = Boolean.FALSE;
	private Boolean uiRememberPosition = Boolean.FALSE;
	private @Nullable String uiLastGroup;
	private @Nullable Integer uiLastScroll;
	private @Nullable String uiLastSheet;

	// ---- HUD ------------------------------------------------------------------------------------
	/** Where each HUD element is, by its config key; elements without an entry use their defaults. */
	private Map<String, HudLayoutEntry> hudLayout = new LinkedHashMap<>();

	// ---- item rarity ---------------------------------------------------------------------------------
	private Boolean rarityHighlight = Boolean.TRUE;
	private String rarityStyle = RarityHighlight.Style.OUTLINE_BACKGROUND.name();
	/** How strong the background styles are, in percent. */
	private Integer rarityOpacity = 45;
	private Boolean rarityInInventories = Boolean.TRUE;
	private Boolean rarityInHotbar = Boolean.TRUE;
	private Boolean rarityInStorage = Boolean.TRUE;

	// ---- storage ---------------------------------------------------------------------------------
	private Boolean storageOverlay = Boolean.TRUE;
	/** Columns of pages in the storage overlay; 0 fits as many as the window allows, up to three. */
	private Integer storageColumns = 0;
	/** Placement and size of the player inventory and page jump bar inside the storage overlay. */
	private String storageLayout = StorageOverlay.InventoryLayout.CENTERED_LARGE.name();
	/** Whether ender chests and backpacks are shown together, in separate sections, or in separate tabs. */
	private String storageSplit = StorageOverlay.SplitMode.OFF.name();

	// ---- item prices -----------------------------------------------------------------------------
	private Boolean priceTooltips = Boolean.TRUE;
	private Boolean priceBazaar = Boolean.TRUE;
	private Boolean priceAuction = Boolean.TRUE;
	private String priceAvgBin = Prices.AvgBinMode.THREE_DAY.name();
	private Boolean priceEstimatedValue = Boolean.TRUE;
	private Boolean priceCompact = Boolean.FALSE;

	// ---- estimated value -------------------------------------------------------------------------
	private Boolean estValueEnabled = Boolean.TRUE;
	private Boolean estValueBreakdown = Boolean.TRUE;
	private Boolean estValueContainer = Boolean.TRUE;
	private Boolean estValueChestProfit = Boolean.TRUE;
	private Boolean estValueTrade = Boolean.TRUE;
	private Boolean estValueIgnoreCosmetics = Boolean.FALSE;

	/** A HUD element's saved position, size and background opacity; any part may be missing. */
	public record HudLayoutEntry(@Nullable Integer x, @Nullable Integer y, @Nullable Integer scale, @Nullable Integer opacity) {
	}

	public static Path configFile() {
		return FabricLoader.getInstance().getConfigDir().resolve("emskyblock").resolve("config.json");
	}

	public static EMSkyblockConfig load() {
		return load(configFile());
	}

	/** Reads the config saved in {@code file}, or starts from the defaults when there is none or it's unreadable. */
	public static EMSkyblockConfig load(Path file) {
		EMSkyblockConfig config = null;
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				config = GSON.fromJson(reader, EMSkyblockConfig.class);
			} catch (IOException | JsonParseException | IllegalStateException exception) {
				EMSkyblockClient.LOGGER.warn("Could not read the EMSkyblock config {}; starting from defaults.", file, exception);
			}
			if (config == null) {
				keepBrokenCopy(file);
			}
		}
		if (config == null) {
			config = new EMSkyblockConfig();
		}
		config.file = file;
		config.save();
		config.flush();
		return config;
	}

	/** Keeps an unreadable config as {@code <name>.broken}, so the defaults don't overwrite it for good. */
	private static void keepBrokenCopy(Path file) {
		try {
			Files.copy(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException exception) {
			EMSkyblockClient.LOGGER.warn("Could not keep a copy of the unreadable config {}.", file, exception);
		}
	}

	/** Marks the config changed; it's written once it has been left alone for a moment ({@link #flushIfDue()}). */
	public void save() {
		lastChangeMillis = System.currentTimeMillis();
		dirty = true;
	}

	/** Writes the config if it changed and has been left alone for a moment; call every client tick. */
	public void flushIfDue() {
		if (dirty && System.currentTimeMillis() - lastChangeMillis >= SAVE_DELAY_MILLIS) {
			flush();
		}
	}

	/** Writes the config now if it changed; returns false if that failed. */
	public boolean flush() {
		if (!dirty) {
			return true;
		}
		try {
			AtomicFiles.writeString(file, GSON.toJson(this));
			dirty = false;
			return true;
		} catch (IOException exception) {
			// Stays pending and is tried again after the save delay, for example if the file was locked.
			lastChangeMillis = System.currentTimeMillis();
			EMSkyblockClient.LOGGER.warn("Failed to save the EMSkyblock config {}; trying again shortly.", file, exception);
			return false;
		}
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	// ---- menus ----------------------------------------------------------------------------------

	public boolean settingsUiDark() {
		return settingsUiDark == null || settingsUiDark;
	}

	public void setSettingsUiDark(boolean dark) {
		settingsUiDark = dark;
		save();
	}

	public int uiAccent() {
		return uiAccent == null ? UI_ACCENT_DEFAULT : uiAccent | 0xFF000000;
	}

	public void setUiAccent(int argb) {
		uiAccent = argb | 0xFF000000;
		save();
	}

	public UiFontFamily uiFont() {
		return UiFontFamily.byName(uiFont);
	}

	public void setUiFont(UiFontFamily family) {
		uiFont = family.name();
		save();
	}

	public UiCodeFont uiCodeFont() {
		return UiCodeFont.byName(uiCodeFont);
	}

	public void setUiCodeFont(UiCodeFont font) {
		uiCodeFont = font.name();
		save();
	}

	/** Code text size in percent. */
	public int uiCodeSize() {
		return clamp(uiCodeSize == null ? 100 : uiCodeSize, UI_CODE_SIZE_MIN, UI_CODE_SIZE_MAX);
	}

	public void setUiCodeSize(int percent) {
		uiCodeSize = clamp(percent, UI_CODE_SIZE_MIN, UI_CODE_SIZE_MAX);
		save();
	}

	/** Menu text size in percent; code has {@link #uiCodeSize()}. */
	public int uiTextSize() {
		return clamp(uiTextSize == null ? 100 : uiTextSize, UI_TEXT_SIZE_MIN, UI_TEXT_SIZE_MAX);
	}

	public void setUiTextSize(int percent) {
		uiTextSize = clamp(percent, UI_TEXT_SIZE_MIN, UI_TEXT_SIZE_MAX);
		save();
	}

	public UiMotion uiMotion() {
		return UiMotion.byName(uiMotion);
	}

	public void setUiMotion(UiMotion motion) {
		uiMotion = motion.name();
		save();
	}

	/** How strongly the world behind the menus is blurred, in percent of Minecraft's blur setting. */
	public int uiBackgroundBlur() {
		return clamp(uiBackgroundBlur == null ? 100 : uiBackgroundBlur, 0, 100);
	}

	public void setUiBackgroundBlur(int percent) {
		uiBackgroundBlur = clamp(percent, 0, 100);
		save();
	}

	/** How strongly the world behind the menus is darkened, in percent. */
	public int uiBackgroundDim() {
		return clamp(uiBackgroundDim == null ? 100 : uiBackgroundDim, 0, 100);
	}

	public void setUiBackgroundDim(int percent) {
		uiBackgroundDim = clamp(percent, 0, 100);
		save();
	}

	public int uiPanelOpacity() {
		return clamp(uiPanelOpacity == null ? 100 : uiPanelOpacity, UI_PANEL_OPACITY_MIN, 100);
	}

	public void setUiPanelOpacity(int percent) {
		uiPanelOpacity = clamp(percent, UI_PANEL_OPACITY_MIN, 100);
		save();
	}

	/** How round the corners of panels, cards and buttons are, in percent of their usual radius. */
	public int uiCornerRoundness() {
		return clamp(uiCornerRoundness == null ? 100 : uiCornerRoundness, 0, 100);
	}

	public void setUiCornerRoundness(int percent) {
		uiCornerRoundness = clamp(percent, 0, 100);
		save();
	}

	public boolean uiCompactCards() {
		return uiCompactCards != null && uiCompactCards;
	}

	public void setUiCompactCards(boolean compact) {
		uiCompactCards = compact;
		save();
	}

	public boolean uiCategoryColors() {
		return uiCategoryColors == null || uiCategoryColors;
	}

	public void setUiCategoryColors(boolean colors) {
		uiCategoryColors = colors;
		save();
	}

	public boolean uiHighContrast() {
		return uiHighContrast != null && uiHighContrast;
	}

	public void setUiHighContrast(boolean highContrast) {
		uiHighContrast = highContrast;
		save();
	}

	/** Whether the settings screen opens where it was left: the category, the scroll and the open sheet. */
	public boolean uiRememberPosition() {
		return uiRememberPosition != null && uiRememberPosition;
	}

	public void setUiRememberPosition(boolean remember) {
		uiRememberPosition = remember;
		if (!remember) {
			uiLastGroup = null;
			uiLastScroll = null;
			uiLastSheet = null;
		}
		save();
	}

	public @Nullable String uiLastGroup() {
		return uiLastGroup;
	}

	public int uiLastScroll() {
		return uiLastScroll == null ? 0 : Math.max(0, uiLastScroll);
	}

	public @Nullable String uiLastSheet() {
		return uiLastSheet;
	}

	public void setUiLastPosition(@Nullable String group, int scroll, @Nullable String sheet) {
		uiLastGroup = group;
		uiLastScroll = Math.max(0, scroll);
		uiLastSheet = sheet;
		save();
	}

	// ---- HUD ------------------------------------------------------------------------------------

	/** The saved HUD layout by element config key; don't change it, use {@link #setHudLayout}. */
	public Map<String, HudLayoutEntry> hudLayout() {
		if (hudLayout == null) {
			hudLayout = new LinkedHashMap<>();
		}
		return hudLayout;
	}

	public void setHudLayout(String key, int x, int y, int scale, int opacity) {
		hudLayout().put(key, new HudLayoutEntry(x, y, scale, opacity));
		save();
	}

	// ---- item rarity ---------------------------------------------------------------------------------

	public boolean rarityHighlight() {
		return rarityHighlight == null || rarityHighlight;
	}

	public void setRarityHighlight(boolean on) {
		rarityHighlight = on;
		save();
	}

	public RarityHighlight.Style rarityStyle() {
		return RarityHighlight.Style.byName(rarityStyle);
	}

	public void setRarityStyle(RarityHighlight.Style style) {
		rarityStyle = style.name();
		save();
	}

	public int rarityOpacity() {
		return clamp(rarityOpacity == null ? 45 : rarityOpacity, 10, 100);
	}

	public void setRarityOpacity(int percent) {
		rarityOpacity = clamp(percent, 10, 100);
		save();
	}

	public boolean rarityInInventories() {
		return rarityInInventories == null || rarityInInventories;
	}

	public void setRarityInInventories(boolean on) {
		rarityInInventories = on;
		save();
	}

	public boolean rarityInHotbar() {
		return rarityInHotbar == null || rarityInHotbar;
	}

	public void setRarityInHotbar(boolean on) {
		rarityInHotbar = on;
		save();
	}

	public boolean rarityInStorage() {
		return rarityInStorage == null || rarityInStorage;
	}

	public void setRarityInStorage(boolean on) {
		rarityInStorage = on;
		save();
	}

	public void resetRarity() {
		rarityHighlight = Boolean.TRUE;
		rarityStyle = RarityHighlight.Style.OUTLINE_BACKGROUND.name();
		rarityOpacity = 45;
		rarityInInventories = Boolean.TRUE;
		rarityInHotbar = Boolean.TRUE;
		rarityInStorage = Boolean.TRUE;
		save();
	}

	// ---- storage ---------------------------------------------------------------------------------

	public boolean storageOverlay() {
		return storageOverlay == null || storageOverlay;
	}

	public void setStorageOverlay(boolean on) {
		storageOverlay = on;
		save();
	}

	public int storageColumns() {
		return clamp(storageColumns == null ? 0 : storageColumns, 0, 4);
	}

	public void setStorageColumns(int columns) {
		storageColumns = clamp(columns, 0, 4);
		save();
	}

	public StorageOverlay.InventoryLayout storageLayout() {
		return StorageOverlay.InventoryLayout.byName(storageLayout);
	}

	public void setStorageLayout(StorageOverlay.InventoryLayout layout) {
		storageLayout = (layout == null ? StorageOverlay.InventoryLayout.CENTERED_LARGE : layout).name();
		save();
	}

	public StorageOverlay.SplitMode storageSplit() {
		return StorageOverlay.SplitMode.byName(storageSplit);
	}

	public void setStorageSplit(StorageOverlay.SplitMode mode) {
		storageSplit = (mode == null ? StorageOverlay.SplitMode.OFF : mode).name();
		save();
	}

	public void resetStorage() {
		storageOverlay = Boolean.TRUE;
		storageColumns = 0;
		storageLayout = StorageOverlay.InventoryLayout.CENTERED_LARGE.name();
		storageSplit = StorageOverlay.SplitMode.OFF.name();
		save();
	}

	// ---- item prices -----------------------------------------------------------------------------

	public boolean priceTooltips() {
		return priceTooltips == null || priceTooltips;
	}

	public void setPriceTooltips(boolean on) {
		priceTooltips = on;
		save();
	}

	public boolean priceBazaar() {
		return priceBazaar == null || priceBazaar;
	}

	public void setPriceBazaar(boolean on) {
		priceBazaar = on;
		save();
	}

	public boolean priceAuction() {
		return priceAuction == null || priceAuction;
	}

	public void setPriceAuction(boolean on) {
		priceAuction = on;
		save();
	}

	public Prices.AvgBinMode priceAvgBin() {
		return Prices.AvgBinMode.byName(priceAvgBin);
	}

	public void setPriceAvgBin(Prices.AvgBinMode mode) {
		priceAvgBin = (mode == null ? Prices.AvgBinMode.THREE_DAY : mode).name();
		save();
	}

	public boolean priceEstimatedValue() {
		return priceEstimatedValue == null || priceEstimatedValue;
	}

	public void setPriceEstimatedValue(boolean on) {
		priceEstimatedValue = on;
		save();
	}

	public boolean priceCompact() {
		return priceCompact != null && priceCompact;
	}

	public void setPriceCompact(boolean on) {
		priceCompact = on;
		save();
	}

	public void resetPrices() {
		priceTooltips = Boolean.TRUE;
		priceBazaar = Boolean.TRUE;
		priceAuction = Boolean.TRUE;
		priceAvgBin = Prices.AvgBinMode.THREE_DAY.name();
		priceEstimatedValue = Boolean.TRUE;
		priceCompact = Boolean.FALSE;
		save();
	}

	// ---- estimated value -------------------------------------------------------------------------

	public boolean estValueEnabled() {
		return estValueEnabled == null || estValueEnabled;
	}

	public void setEstValueEnabled(boolean on) {
		estValueEnabled = on;
		save();
	}

	public boolean estValueBreakdown() {
		return estValueBreakdown == null || estValueBreakdown;
	}

	public void setEstValueBreakdown(boolean on) {
		estValueBreakdown = on;
		save();
	}

	public boolean estValueContainer() {
		return estValueContainer == null || estValueContainer;
	}

	public void setEstValueContainer(boolean on) {
		estValueContainer = on;
		save();
	}

	public boolean estValueChestProfit() {
		return estValueChestProfit == null || estValueChestProfit;
	}

	public void setEstValueChestProfit(boolean on) {
		estValueChestProfit = on;
		save();
	}

	public boolean estValueTrade() {
		return estValueTrade == null || estValueTrade;
	}

	public void setEstValueTrade(boolean on) {
		estValueTrade = on;
		save();
	}

	public boolean estValueIgnoreCosmetics() {
		return estValueIgnoreCosmetics != null && estValueIgnoreCosmetics;
	}

	public void setEstValueIgnoreCosmetics(boolean on) {
		estValueIgnoreCosmetics = on;
		save();
	}

	public void resetEstimatedValue() {
		estValueEnabled = Boolean.TRUE;
		estValueBreakdown = Boolean.TRUE;
		estValueContainer = Boolean.TRUE;
		estValueChestProfit = Boolean.TRUE;
		estValueTrade = Boolean.TRUE;
		estValueIgnoreCosmetics = Boolean.FALSE;
		save();
	}

	public void resetMenuSettings() {
		settingsUiDark = Boolean.TRUE;
		uiAccent = UI_ACCENT_DEFAULT;
		uiFont = UiFontFamily.NUNITO.name();
		uiCodeFont = UiCodeFont.JETBRAINS_MONO.name();
		uiCodeSize = 100;
		uiTextSize = 100;
		uiMotion = UiMotion.NORMAL.name();
		uiBackgroundBlur = 100;
		uiBackgroundDim = 100;
		uiPanelOpacity = 100;
		uiCornerRoundness = 100;
		uiCompactCards = Boolean.FALSE;
		uiCategoryColors = Boolean.TRUE;
		uiHighContrast = Boolean.FALSE;
		uiRememberPosition = Boolean.FALSE;
		uiLastGroup = null;
		uiLastScroll = null;
		uiLastSheet = null;
		save();
	}
}
