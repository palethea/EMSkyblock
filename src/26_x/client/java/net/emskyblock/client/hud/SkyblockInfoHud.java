package net.emskyblock.client.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.gui.ui.UiOpacity;
import net.emskyblock.client.gui.ui.UiShapes;
import net.emskyblock.client.gui.ui.UiText;
import net.emskyblock.client.gui.ui.UiTheme;
import net.emskyblock.client.skyblock.SkyblockLocation;
import net.emskyblock.client.util.EMSkyblockTexts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The SkyBlock Info HUD element: the island, area, purse and bits, each of which can be turned off. In the HUD
 * Layout editor outside SkyBlock it shows sample values, so it can still be placed.
 */
public final class SkyblockInfoHud extends HudElement {
	public static final HudElementId ID = HudElementId.of("skyblock_info", EMSkyblockTexts.HUD_INFO_TITLE);
	private static final int PADDING = 6;
	private static final int LINE_GAP = 3;
	private static final int COLUMN_GAP = 8;
	private static final int RADIUS = 6;
	private static final int BACKGROUND = 0xFF101413;
	private static final int LABEL = 0xFFAAB4AE;
	private static final int VALUE = 0xFFF2F5F3;
	private static final int PURSE = 0xFFFFC94D;
	private static final int BITS = 0xFF6FD8FF;

	private record Line(Component label, String value, int color) {
	}

	public SkyblockInfoHud() {
		super(ID);
	}

	private static List<Line> lines(boolean preview) {
		EMSkyblockConfig config = EMSkyblockClient.config();
		boolean real = SkyblockLocation.onSkyblock();
		List<Line> lines = new ArrayList<>();
		if (config.infoHudIsland()) {
			lines.add(new Line(Component.translatable(EMSkyblockTexts.HUD_INFO_ISLAND), real ? SkyblockLocation.island().displayName() : "Hub", VALUE));
		}
		if (config.infoHudArea()) {
			String area = real ? SkyblockLocation.area() : "Village";
			lines.add(new Line(Component.translatable(EMSkyblockTexts.HUD_INFO_AREA), area == null ? "-" : area, VALUE));
		}
		if (config.infoHudPurse()) {
			String purse = real ? (SkyblockLocation.purse().isPresent() ? coins(SkyblockLocation.purse().getAsDouble()) : "-") : "1,234,567";
			lines.add(new Line(Component.translatable(EMSkyblockTexts.HUD_INFO_PURSE), purse, PURSE));
		}
		if (config.infoHudBits()) {
			String bits = real ? (SkyblockLocation.bits().isPresent() ? String.format(Locale.ROOT, "%,d", SkyblockLocation.bits().getAsInt()) : "-") : "5,000";
			lines.add(new Line(Component.translatable(EMSkyblockTexts.HUD_INFO_BITS), bits, BITS));
		}
		return lines;
	}

	private static String coins(double value) {
		return value == Math.floor(value) ? String.format(Locale.ROOT, "%,d", (long) value) : String.format(Locale.ROOT, "%,.1f", value);
	}

	private static int labelWidth(Font font, List<Line> lines) {
		int width = 0;
		for (Line line : lines) {
			width = Math.max(width, UiText.width(font, line.label(), UiText.Size.LABEL));
		}
		return width;
	}

	@Override
	public HudPlacement.PanelDimensions size(Minecraft client, boolean preview) {
		List<Line> lines = lines(preview);
		if (lines.isEmpty()) {
			return new HudPlacement.PanelDimensions(0, 0);
		}
		int valueWidth = 0;
		for (Line line : lines) {
			valueWidth = Math.max(valueWidth, UiText.glyphsWidth(client.font, line.value(), UiText.Size.BODY));
		}
		int lineHeight = UiText.lineHeight(client.font, UiText.Size.BODY);
		int width = PADDING * 2 + labelWidth(client.font, lines) + COLUMN_GAP + valueWidth;
		int height = PADDING * 2 + lines.size() * lineHeight + (lines.size() - 1) * LINE_GAP;
		return new HudPlacement.PanelDimensions(width, height);
	}

	@Override
	public HudPlacement.Position defaultPosition(int screenWidth, int screenHeight, HudPlacement.PanelDimensions dimensions) {
		return HudPlacement.Anchor.TOP_LEFT.place(screenWidth, screenHeight, dimensions);
	}

	@Override
	public boolean visible(Minecraft client) {
		return EMSkyblockClient.config().infoHud() && SkyblockLocation.onSkyblock();
	}

	@Override
	public void render(GuiGraphicsExtractor context, Minecraft client, boolean preview, float backgroundOpacity) {
		List<Line> lines = lines(preview);
		HudPlacement.PanelDimensions size = size(client, preview);
		if (size.empty()) {
			return;
		}
		UiShapes.roundedRect(context, 0, 0, size.width(), size.height(), RADIUS, UiTheme.fade(BACKGROUND, backgroundOpacity));
		int lineHeight = UiText.lineHeight(client.font, UiText.Size.BODY);
		int valueX = PADDING + labelWidth(client.font, lines) + COLUMN_GAP;
		int y = PADDING;
		float opacity = UiOpacity.get();
		UiOpacity.set(1.0F);
		for (Line line : lines) {
			UiText.drawCentered(context, client.font, line.label(), UiText.Size.LABEL, PADDING, y + lineHeight / 2, LABEL);
			UiText.drawGlyphs(context, client.font, line.value(), UiText.Size.BODY, valueX, y + (lineHeight - capHeight(client)) / 2.0F, line.color());
			y += lineHeight + LINE_GAP;
		}
		UiOpacity.set(opacity);
	}

	/** Roughly how tall the value font's capitals are, to center values on their label. */
	private static int capHeight(Minecraft client) {
		return Math.round(UiText.lineHeight(client.font, UiText.Size.BODY) * 0.7F);
	}
}
