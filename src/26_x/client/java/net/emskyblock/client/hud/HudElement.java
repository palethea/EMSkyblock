package net.emskyblock.client.hud;

import net.emskyblock.client.gui.ui.UiRasterScale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * One element of EMSkyblock's HUD. A feature extends this and registers it with {@link HudLayout#register}; the
 * layout then draws it at the player's saved position, size and background opacity, and the HUD Layout editor
 * lets the player move and resize it.
 *
 * <p>An element draws at its own, unscaled size from (0, 0): the layout applies the position and scale.
 */
public abstract class HudElement {
	private final HudElementId id;

	protected HudElement(HudElementId id) {
		this.id = id;
	}

	public final HudElementId id() {
		return id;
	}

	/**
	 * The element's size at 100%, as it draws now. {@code preview} is true in the HUD Layout editor, where an
	 * element shows sample content when it has nothing to show, so it can still be placed.
	 */
	public abstract HudPlacement.PanelDimensions size(Minecraft client, boolean preview);

	/** Where it goes until the player moves it. */
	public abstract HudPlacement.Position defaultPosition(int screenWidth, int screenHeight, HudPlacement.PanelDimensions dimensions);

	/** Whether it shows on the HUD now: its feature is on, and the player is somewhere it applies. */
	public abstract boolean visible(Minecraft client);

	/**
	 * Draws the element at its own size from (0, 0). {@code backgroundOpacity} (0 to 1) is for its background only;
	 * text and icons stay solid.
	 */
	public abstract void render(GuiGraphicsExtractor context, Minecraft client, boolean preview, float backgroundOpacity);

	/** Its background opacity, in percent, until the player changes it. */
	public int defaultOpacityPercent() {
		return 70;
	}

	/** Draws the element at {@code x, y} and {@code scalePercent} of its size. */
	public final void renderAt(GuiGraphicsExtractor context, Minecraft client, int x, int y, int scalePercent, int opacityPercent, boolean preview) {
		float scale = scalePercent / 100.0F;
		context.pose().pushMatrix();
		// The menu toolkit's text and icons are rasterized for the scale, so they stay sharp at any size.
		UiRasterScale.set(scale);
		try {
			context.pose().translate(x, y);
			context.pose().scale(scale, scale);
			render(context, client, preview, opacityPercent / 100.0F);
		} finally {
			UiRasterScale.reset();
			context.pose().popMatrix();
		}
	}
}
