package net.emskyblock.client.gui.ui;

import java.util.List;
import net.emskyblock.client.gui.hub.HubIcons;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * A right-click menu: a short list of actions at the mouse, kept on screen. Clicking an item runs it,
 * clicking anywhere else or pressing Esc closes the menu. It fades in quickly and closes at once, so
 * the click that closes it can do its own thing right away.
 *
 * <p>A menu taller than the screen, such as the world map's list of many worlds, fills the height it
 * has and scrolls with the mouse wheel or its scrollbar, opening scrolled to the checked item. Screens pass
 * it the wheel ({@link #mouseScrolled}) and presses, drags and releases on its scrollbar
 * ({@link #pressScrollbar}, {@link #mouseDragged}, {@link #mouseReleased}) before closing it.
 */
public final class UiContextMenu {
	private static final int ITEM_HEIGHT = 20;
	private static final int PADDING = 4;
	private static final int MIN_WIDTH = 120;
	/** The gap a menu keeps from the screen's edges. */
	private static final int SCREEN_MARGIN = 4;
	private static final int FADE_HEIGHT = 10;

	/**
	 * One action; a {@code danger} item (such as delete) is drawn in the warning color. A {@code checked}
	 * item is one of a choice: it shows a check mark when it's the one chosen, and null leaves it out.
	 */
	public record Item(Component label, boolean enabled, boolean danger, Runnable action, @Nullable Boolean checked) {
		public Item(Component label, boolean enabled, boolean danger, Runnable action) {
			this(label, enabled, danger, action, null);
		}

		public static Item of(Component label, Runnable action) {
			return new Item(label, true, false, action);
		}

		/** One of a choice, checked when it's the one chosen. */
		public static Item choice(Component label, boolean chosen, Runnable action) {
			return new Item(label, true, false, action, chosen);
		}
	}

	private static final int CHECK_SIZE = 10;

	private final Font font;
	private final UiAnim anim;
	private final List<Item> items;
	private final String key = "menu:" + System.identityHashCode(this);
	private final int anchorX;
	private final int anchorY;
	private int x;
	private int y;
	private int width;
	private int height;
	private boolean closed;
	private final UiScrollArea scroll = new UiScrollArea();
	private boolean scrolledToChoice;

	public UiContextMenu(Font font, UiAnim anim, int mouseX, int mouseY, List<Item> items) {
		this.font = font;
		this.anim = anim;
		this.items = List.copyOf(items);
		this.anchorX = mouseX;
		this.anchorY = mouseY;
		anim.set(key, 0.0F);
	}

	public boolean isClosed() {
		return closed;
	}

	public void close() {
		closed = true;
	}

	public void render(GuiGraphicsExtractor context, UiTheme theme, int mouseX, int mouseY, int screenWidth, int screenHeight) {
		if (closed) {
			return;
		}
		// When some items are a choice, every label moves over to make room for the check mark.
		int indent = items.stream().anyMatch(item -> item.checked() != null) ? CHECK_SIZE + 6 : 0;
		int contentHeight = items.size() * ITEM_HEIGHT;
		// Never taller than the screen: what doesn't fit scrolls.
		height = Math.min(contentHeight + PADDING * 2, Math.max(ITEM_HEIGHT + PADDING * 2, screenHeight - SCREEN_MARGIN * 2));
		boolean scrolls = contentHeight + PADDING * 2 > height;
		width = MIN_WIDTH;
		for (Item item : items) {
			width = Math.max(width, UiText.width(font, item.label(), UiText.Size.BODY) + 24 + indent + (scrolls ? UiScrollArea.GUTTER : 0));
		}
		// Opens down and right from the mouse, flipping when it would leave the screen; a menu that fits
		// neither below nor above the mouse slides up until its bottom is on screen.
		x = anchorX + width + SCREEN_MARGIN > screenWidth ? Math.max(SCREEN_MARGIN, anchorX - width) : anchorX;
		if (anchorY + height + SCREEN_MARGIN <= screenHeight) {
			y = anchorY;
		} else if (anchorY - height >= SCREEN_MARGIN) {
			y = anchorY - height;
		} else {
			y = Math.max(SCREEN_MARGIN, screenHeight - SCREEN_MARGIN - height);
		}
		scroll.setBounds(x, y + PADDING, width - PADDING, height - PADDING * 2);
		scroll.setContentHeight(contentHeight);
		if (!scrolledToChoice) {
			scrolledToChoice = true;
			for (int i = 0; i < items.size(); i++) {
				if (Boolean.TRUE.equals(items.get(i).checked())) {
					// The chosen item in the middle, as far as the list allows.
					scroll.jumpTo(i * ITEM_HEIGHT - (scroll.height() - ITEM_HEIGHT) / 2.0);
					anim.set(key + ":scroll", (float) scroll.target());
				}
			}
		}
		scroll.animate(anim, key + ":scroll", mouseX, mouseY);
		int itemWidth = width - (scrolls ? UiScrollArea.GUTTER : 0);

		float shown = anim.towards(key, 1.0F, 22.0F);
		UiOpacity.set(shown);
		context.pose().pushMatrix();
		context.pose().translate(0.0F, (1.0F - shown) * -3.0F);
		UiShapes.shadow(context, x, y, width, height, 8, 10, theme.shadow());
		UiShapes.borderedRect(context, x, y, width, height, 8, theme.surface(), theme.line());
		scroll.begin(context);
		for (int i = 0; i < items.size(); i++) {
			Item item = items.get(i);
			int top = itemTop(i);
			if (top + ITEM_HEIGHT <= scroll.y() || top >= scroll.y() + scroll.height()) {
				continue;
			}
			boolean hovered = item.enabled() && !scroll.dragging() && onItem(mouseX, mouseY, i, itemWidth);
			if (hovered) {
				UiShapes.roundedRect(context, x + PADDING, top, itemWidth - PADDING * 2, ITEM_HEIGHT, 5, item.danger() ? UiTheme.fade(theme.warning(), 0.16F) : theme.hover());
			}
			int color = !item.enabled() ? UiTheme.fade(theme.muted(), 0.7F) : item.danger() ? theme.warning() : theme.text();
			if (Boolean.TRUE.equals(item.checked())) {
				UiIcons.draw(context, HubIcons.CHECK, x + 12, top + (ITEM_HEIGHT - CHECK_SIZE) / 2, CHECK_SIZE, theme.accent());
			}
			UiText.drawCentered(context, font, item.label(), UiText.Size.BODY, x + 12 + indent, top + ITEM_HEIGHT / 2, color);
		}
		scroll.end(context, theme.surface(), FADE_HEIGHT, UiTheme.fade(theme.muted(), 0.5F), theme.muted());
		context.pose().popMatrix();
		UiOpacity.reset();
	}

	/** Handles a click anywhere while the menu is open: runs the clicked item, and always closes. */
	public void mouseClicked(double mouseX, double mouseY) {
		if (closed) {
			return;
		}
		closed = true;
		int itemWidth = width - (scroll.maxScroll() > 0 ? UiScrollArea.GUTTER : 0);
		for (int i = 0; i < items.size(); i++) {
			Item item = items.get(i);
			if (item.enabled() && onItem(mouseX, mouseY, i, itemWidth)) {
				item.action().run();
				return;
			}
		}
	}

	/** Scrolls a menu taller than the screen; true when the wheel was over the menu, which keeps it open. */
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		if (closed || !contains(mouseX, mouseY)) {
			return false;
		}
		scroll.scroll(mouseX, mouseY, amount);
		return true;
	}

	/** Starts dragging the scrollbar of a menu that scrolls; true when the press was on it, which keeps the menu open. */
	public boolean pressScrollbar(double mouseX, double mouseY) {
		return !closed && scroll.mouseClicked(mouseX, mouseY);
	}

	public boolean mouseDragged(double mouseY) {
		return !closed && scroll.mouseDragged(mouseY);
	}

	public boolean mouseReleased() {
		return scroll.mouseReleased();
	}

	/** For UI snapshot checks: how far the menu is scrolled, and how far it can be. */
	public int scrollOffsetForSnapshot() {
		return scroll.offset();
	}

	public int maxScrollForSnapshot() {
		return scroll.maxScroll();
	}

	/** For UI snapshot checks: the menu's bounds as x, y, width, height. */
	public int[] boundsForSnapshot() {
		return new int[] {x, y, width, height};
	}

	private int itemTop(int index) {
		return y + PADDING + index * ITEM_HEIGHT - scroll.offset();
	}

	/** On the item's row, and inside the part of the menu that shows items, so a row scrolled out of view can't be hit. */
	private boolean onItem(double mouseX, double mouseY, int index, int itemWidth) {
		return contains(mouseX, mouseY, x, itemTop(index), itemWidth, ITEM_HEIGHT)
			&& mouseY >= scroll.y() && mouseY < scroll.y() + scroll.height();
	}

	/** Whether the click lands on the menu itself, so the screen doesn't also act on it. */
	public boolean contains(double mouseX, double mouseY) {
		return contains(mouseX, mouseY, x, y, width, height);
	}

	private static boolean contains(double mouseX, double mouseY, int x, int y, int width, int height) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}
}
