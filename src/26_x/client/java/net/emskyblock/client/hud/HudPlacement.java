package net.emskyblock.client.hud;

/** Sizes and positions of HUD elements, in GUI pixels. */
public final class HudPlacement {
	/** The gap kept between an element and the screen's edge by default. */
	public static final int MARGIN = 8;

	private HudPlacement() {
	}

	public record PanelDimensions(int width, int height) {
		public boolean empty() {
			return width <= 0 || height <= 0;
		}
	}

	public record Position(int x, int y) {
	}

	/** {@code unscaled} at {@code scalePercent} of its size. */
	public static PanelDimensions scaled(PanelDimensions unscaled, int scalePercent) {
		float scale = scalePercent / 100.0F;
		return new PanelDimensions(Math.round(unscaled.width() * scale), Math.round(unscaled.height() * scale));
	}

	/** A corner or edge of the screen, for an element's default spot. */
	public enum Anchor {
		TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, LEFT_CENTER, RIGHT_CENTER;

		/** Where an element of {@code dimensions} sits at this anchor, {@link #MARGIN} away from the edges. */
		public Position place(int screenWidth, int screenHeight, PanelDimensions dimensions) {
			int left = MARGIN;
			int right = screenWidth - MARGIN - dimensions.width();
			int top = MARGIN;
			int bottom = screenHeight - MARGIN - dimensions.height();
			int middle = (screenHeight - dimensions.height()) / 2;
			return switch (this) {
				case TOP_LEFT -> new Position(left, top);
				case TOP_RIGHT -> new Position(right, top);
				case BOTTOM_LEFT -> new Position(left, bottom);
				case BOTTOM_RIGHT -> new Position(right, bottom);
				case LEFT_CENTER -> new Position(left, middle);
				case RIGHT_CENTER -> new Position(right, middle);
			};
		}
	}
}
