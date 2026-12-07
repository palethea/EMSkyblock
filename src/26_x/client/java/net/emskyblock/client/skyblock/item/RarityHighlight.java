package net.emskyblock.client.skyblock.item;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.gui.ui.UiShapes;
import net.emskyblock.client.gui.ui.UiTheme;
import net.emskyblock.client.skyblock.SkyblockLocation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Colors a SkyBlock item's slot by its rarity, drawn before the item. Where it's drawn (inventories, the hotbar, the
 * storage overlay) and how ({@link Style}) are settings.
 */
public final class RarityHighlight {
	/** How the rarity color is drawn around a 16 by 16 item. */
	public enum Style {
		OUTLINE, BACKGROUND, OUTLINE_BACKGROUND, ROUNDED, GRADIENT;

		/** The language key of the style's name. */
		public String labelKey() {
			return "emskyblock.option.rarity.style." + name().toLowerCase(Locale.ROOT);
		}

		public static Style byName(@Nullable String name) {
			for (Style style : values()) {
				if (style.name().equals(name)) {
					return style;
				}
			}
			return OUTLINE_BACKGROUND;
		}
	}

	/** Where a highlight is being drawn, each with its own switch. */
	public enum Place {
		INVENTORY, HOTBAR, STORAGE
	}

	/**
	 * Rarities by item, so the lore isn't read for every slot every frame. Hypixel replaces an item's stack when it
	 * changes, so a remembered rarity stays right; stacks no longer drawn are let go.
	 */
	private static final Map<ItemStack, Optional<Rarity>> RARITIES = new WeakHashMap<>();

	private RarityHighlight() {
	}

	/** Whether highlights are drawn at {@code place} now: the feature and that place are on, in SkyBlock. */
	public static boolean enabled(Place place) {
		EMSkyblockConfig config = EMSkyblockClient.config();
		if (config == null || !config.rarityHighlight() || !SkyblockLocation.onSkyblock()) {
			return false;
		}
		return switch (place) {
			case INVENTORY -> config.rarityInInventories();
			case HOTBAR -> config.rarityInHotbar();
			case STORAGE -> config.rarityInStorage();
		};
	}

	/** Draws the rarity highlight for an item drawn at {@code x, y}, if it's a SkyBlock item with a rarity. */
	public static void draw(GuiGraphicsExtractor context, ItemStack stack, int x, int y, Place place) {
		if (stack.isEmpty() || !enabled(place)) {
			return;
		}
		Rarity rarity = rarity(stack);
		if (rarity != null) {
			EMSkyblockConfig config = EMSkyblockClient.config();
			drawStyle(context, rarity.color(), x, y, config.rarityStyle(), config.rarityOpacity() / 100.0F);
		}
	}

	/** The item's rarity, remembered per stack; null for items without one. */
	public static @Nullable Rarity rarity(ItemStack stack) {
		return RARITIES.computeIfAbsent(stack, item -> {
			if (SkyblockItem.id(item).isEmpty()) {
				return Optional.empty();
			}
			return Optional.ofNullable(Rarity.fromLore(SkyblockItem.lore(item)));
		}).orElse(null);
	}

	/** Draws {@code style} in {@code color}; {@code opacity} (0 to 1) is for the background styles. */
	public static void drawStyle(GuiGraphicsExtractor context, int color, int x, int y, Style style, float opacity) {
		int background = UiTheme.fade(color | 0xFF000000, opacity);
		int outline = UiTheme.fade(color | 0xFF000000, Math.min(1.0F, 0.35F + opacity));
		switch (style) {
			case OUTLINE -> outline(context, x, y, outline);
			case BACKGROUND -> context.fill(x, y, x + 16, y + 16, background);
			case OUTLINE_BACKGROUND -> {
				context.fill(x, y, x + 16, y + 16, background);
				outline(context, x, y, outline);
			}
			case ROUNDED -> UiShapes.roundedRect(context, x, y, 16, 16, 4, background);
			case GRADIENT -> context.fillGradient(x, y, x + 16, y + 16, background & 0x00FFFFFF, background);
		}
	}

	private static void outline(GuiGraphicsExtractor context, int x, int y, int color) {
		context.fill(x, y, x + 16, y + 1, color);
		context.fill(x, y + 15, x + 16, y + 16, color);
		context.fill(x, y + 1, x + 1, y + 15, color);
		context.fill(x + 15, y + 1, x + 16, y + 15, color);
	}
}
