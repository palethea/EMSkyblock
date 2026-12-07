package net.emskyblock.client.skyblock.item;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.gui.ui.UiOpacity;
import net.emskyblock.client.gui.ui.UiStyle;
import net.emskyblock.client.gui.ui.UiTheme;
import net.emskyblock.client.skyblock.SkyblockLocation;
import net.emskyblock.client.versioned.VersionedTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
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

	// ----------
	// Single-quad rarity mask cache
	// Description: Bakes 16x16 white alpha masks for outline, outline+background, and rounded styles so each slot draws as one batched quad instead of 4-9 separate fills/blits.
	// ----------
	private static final int SLOT_SIZE = 16;
	private static final Identifier OUTLINE_TEXTURE = Identifier.fromNamespaceAndPath(EMSkyblockClient.MOD_ID, "rarity_highlight/outline");
	private static boolean outlineBaked;
	private static @Nullable Identifier outlineBgTexture;
	private static int outlineBgOpacityKey = -1;
	private static @Nullable Identifier roundedTexture;
	private static int roundedRadiusKey = -1;
	private static int roundedScaleKey = -1;
	private static int roundedTexSize;
	private static int textureGeneration;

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
		int opaque = color | 0xFF000000;
		switch (style) {
			case OUTLINE -> {
				int outline = UiOpacity.apply(UiTheme.fade(opaque, Math.min(1.0F, 0.35F + opacity)));
				ensureOutlineTexture();
				context.blit(RenderPipelines.GUI_TEXTURED, OUTLINE_TEXTURE, x, y, 0.0F, 0.0F, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE, outline);
			}
			case BACKGROUND -> {
				int background = UiOpacity.apply(UiTheme.fade(opaque, opacity));
				context.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, background);
			}
			case OUTLINE_BACKGROUND -> {
				Identifier texture = outlineBackgroundTexture(opacity);
				context.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE, SLOT_SIZE, UiOpacity.apply(opaque));
			}
			case ROUNDED -> {
				int background = UiOpacity.apply(UiTheme.fade(opaque, opacity));
				float roundness = UiStyle.roundness();
				int radius = roundness >= 1.0F ? 4 : Math.round(4 * roundness);
				if (radius <= 0) {
					context.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, background);
				} else {
					Identifier texture = roundedTexture(radius);
					context.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F, SLOT_SIZE, SLOT_SIZE, roundedTexSize, roundedTexSize, roundedTexSize, roundedTexSize, background);
				}
			}
			case GRADIENT -> {
				int background = UiOpacity.apply(UiTheme.fade(opaque, opacity));
				context.fillGradient(x, y, x + SLOT_SIZE, y + SLOT_SIZE, background & 0x00FFFFFF, background);
			}
		}
	}

	private static void ensureOutlineTexture() {
		if (outlineBaked) {
			return;
		}
		NativeImage image = new NativeImage(SLOT_SIZE, SLOT_SIZE, true);
		for (int i = 0; i < SLOT_SIZE; i++) {
			image.setPixel(i, 0, 0xFFFFFFFF);
			image.setPixel(i, SLOT_SIZE - 1, 0xFFFFFFFF);
			image.setPixel(0, i, 0xFFFFFFFF);
			image.setPixel(SLOT_SIZE - 1, i, 0xFFFFFFFF);
		}
		Minecraft.getInstance().getTextureManager().register(OUTLINE_TEXTURE, new DynamicTexture(() -> "EMSkyblock rarity outline", image));
		outlineBaked = true;
	}

	private static Identifier outlineBackgroundTexture(float opacity) {
		float clamped = Math.clamp(opacity, 0.0F, 1.0F);
		int key = Math.round(clamped * 255.0F);
		if (outlineBgTexture != null && outlineBgOpacityKey == key) {
			return outlineBgTexture;
		}
		Minecraft client = Minecraft.getInstance();
		if (outlineBgTexture != null) {
			client.getTextureManager().release(outlineBgTexture);
		}
		int innerAlpha = key;
		int borderAlpha = Math.round(Math.min(1.0F, 0.35F + clamped) * 255.0F);
		int innerPixel = innerAlpha <= 0 ? 0 : (innerAlpha << 24) | 0xFFFFFF;
		int borderPixel = borderAlpha <= 0 ? 0 : (borderAlpha << 24) | 0xFFFFFF;
		NativeImage image = new NativeImage(SLOT_SIZE, SLOT_SIZE, false);
		for (int py = 0; py < SLOT_SIZE; py++) {
			boolean edgeY = py == 0 || py == SLOT_SIZE - 1;
			for (int px = 0; px < SLOT_SIZE; px++) {
				boolean edge = edgeY || px == 0 || px == SLOT_SIZE - 1;
				image.setPixel(px, py, edge ? borderPixel : innerPixel);
			}
		}
		outlineBgOpacityKey = key;
		outlineBgTexture = Identifier.fromNamespaceAndPath(EMSkyblockClient.MOD_ID, "rarity_highlight/outline_bg_" + textureGeneration++);
		client.getTextureManager().register(outlineBgTexture, new DynamicTexture(() -> "EMSkyblock rarity outline background", image));
		return outlineBgTexture;
	}

	private static Identifier roundedTexture(int radius) {
		int scale = Math.max(1, (int) Math.ceil(Minecraft.getInstance().getWindow().getGuiScale()));
		if (roundedTexture != null && roundedRadiusKey == radius && roundedScaleKey == scale) {
			return roundedTexture;
		}
		Minecraft client = Minecraft.getInstance();
		if (roundedTexture != null) {
			client.getTextureManager().release(roundedTexture);
		}
		int size = SLOT_SIZE * scale;
		float half = size * 0.5F;
		float shapeRadius = Math.min(radius, SLOT_SIZE / 2) * scale;
		NativeImage image = new NativeImage(size, size, false);
		for (int py = 0; py < size; py++) {
			for (int px = 0; px < size; px++) {
				float ax = Math.abs(px + 0.5F - half) - (half - shapeRadius);
				float ay = Math.abs(py + 0.5F - half) - (half - shapeRadius);
				float outside = (float) Math.sqrt(Math.max(ax, 0.0F) * Math.max(ax, 0.0F) + Math.max(ay, 0.0F) * Math.max(ay, 0.0F));
				float distance = outside + Math.min(Math.max(ax, ay), 0.0F) - shapeRadius;
				int alpha = Math.round(Math.clamp(0.5F - distance, 0.0F, 1.0F) * 255.0F);
				image.setPixel(px, py, alpha <= 0 ? 0 : (alpha << 24) | 0xFFFFFF);
			}
		}
		roundedRadiusKey = radius;
		roundedScaleKey = scale;
		roundedTexSize = size;
		roundedTexture = Identifier.fromNamespaceAndPath(EMSkyblockClient.MOD_ID, "rarity_highlight/rounded_" + textureGeneration++);
		client.getTextureManager().register(roundedTexture, VersionedTextures.smoothTexture(() -> "EMSkyblock rarity rounded", image));
		return roundedTexture;
	}
}
