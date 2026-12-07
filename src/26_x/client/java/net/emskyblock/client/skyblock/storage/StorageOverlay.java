package net.emskyblock.client.skyblock.storage;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.gui.ui.UiAnim;
import net.emskyblock.client.gui.ui.UiIcons;
import net.emskyblock.client.gui.ui.UiOpacity;
import net.emskyblock.client.gui.ui.UiScrollArea;
import net.emskyblock.client.gui.ui.UiShapes;
import net.emskyblock.client.gui.ui.UiText;
import net.emskyblock.client.gui.ui.UiTextField;
import net.emskyblock.client.gui.ui.UiTheme;
import net.emskyblock.client.gui.hub.HubIcons;
import net.emskyblock.client.skyblock.item.RarityHighlight;
import net.emskyblock.client.util.EMSkyblockTexts;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.jspecify.annotations.Nullable;

/**
 * The storage overlay: while {@code /storage}, an ender chest page or a backpack is open, the chest screen draws
 * this instead of its own background. Every remembered page is shown in a scrolling grid, the open page among them.
 *
 * <p>The open page stays the real chest: its slots are moved to where the page is drawn, and the player
 * inventory's slots to the inventory panel, so clicking, shift-clicking, dragging and number keys all work as
 * normal. The other pages are pictures from {@link StorageData}; clicking one opens it. The chest screen's slots
 * are laid out again every frame, as scrolling moves the open page.
 *
 * <p>The overlay's state (scroll, search) is kept across the screens Hypixel opens for each page, so moving
 * between pages doesn't jump.
 */
public final class StorageOverlay {
	private static final int SLOT = 18;
	private static final int PAGE_PADDING = 5;
	private static final int PAGE_TITLE = 13;
	private static final int PAGE_WIDTH = SLOT * 9 + PAGE_PADDING * 2;
	private static final int GAP = 6;
	private static final int MARGIN = 8;
	private static final int PANEL_PADDING = 10;
	private static final int HEADER = 28;
	private static final int SEARCH_WIDTH = 150;
	private static final int SEARCH_HEIGHT = 18;
	private static final int BOTTOM_PADDING = 8;
	private static final int LABEL = 12;
	private static final int BOTTOM_HEIGHT = BOTTOM_PADDING * 2 + LABEL + SLOT * 4 + 4;
	private static final int BOTTOM_PANEL_WIDTH = SLOT * 9 + BOTTOM_PADDING * 2;
	private static final int FADE = 8;
	private static final int HIDDEN = -10000;
	/** Opening pages faster than this would send Hypixel commands it ignores. */
	private static final long OPEN_COOLDOWN_MILLIS = 300L;

	private static final Object TEXT_OWNER = new Object();
	private static final UiAnim ANIM = new UiAnim();
	private static final UiScrollArea SCROLL = new UiScrollArea();
	private static final UiTextField SEARCH = new UiTextField(TEXT_OWNER, 48);
	private static final Map<ItemStack, String> SEARCH_TEXT = new IdentityHashMap<>();

	private static @Nullable Layout layout;
	private static int lastCurrentPage = -1;
	private static long lastOpenMillis;
	private static int openingPage = -1;

	/** Where one page is drawn, in content coordinates (before scrolling). */
	private record PageBox(int page, int x, int y, int width, int height, int rows, boolean loaded) {
	}

	/** Everything's position for one frame. */
	private record Layout(
		int panelX, int panelY, int panelWidth, int panelHeight,
		int searchX, int searchY,
		int navX, int navY, boolean nav,
		int inventoryX, int inventoryY,
		List<PageBox> pages, int contentHeight, int currentPage
	) {
		@Nullable PageBox box(int page) {
			for (PageBox box : pages) {
				if (box.page() == page) {
					return box;
				}
			}
			return null;
		}
	}

	private StorageOverlay() {
	}

	/** Whether the overlay replaces this screen: it's a storage screen in SkyBlock and the feature is on. */
	public static boolean active(Object screen) {
		return screen instanceof ContainerScreen container
			&& EMSkyblockClient.config() != null
			&& EMSkyblockClient.config().storageOverlay()
			&& StorageTracker.storageScreen(Minecraft.getInstance()) == container;
	}

	private static ChestMenu menu(ContainerScreen screen) {
		return screen.getMenu();
	}

	// ---- layout ---------------------------------------------------------------------------------

	private static int columns(int screenWidth) {
		int chosen = EMSkyblockClient.config().storageColumns();
		int fit = Math.max(1, (screenWidth - MARGIN * 2 - PANEL_PADDING * 2 - UiScrollArea.GUTTER + GAP) / (PAGE_WIDTH + GAP));
		return Math.clamp(chosen > 0 ? Math.min(chosen, fit) : Math.min(3, fit), 1, 4);
	}

	/** Lays everything out for this frame and puts the chest's slots where they're drawn. */
	public static void layout(ContainerScreen screen) {
		Minecraft client = Minecraft.getInstance();
		StorageScreens.Kind kind = StorageTracker.kind(screen);
		StorageData.Profile profile = StorageData.current(client);
		int current = kind.page();
		ChestMenu menu = menu(screen);

		int columns = columns(screen.width);
		int innerWidth = columns * PAGE_WIDTH + (columns - 1) * GAP + UiScrollArea.GUTTER;
		int panelWidth = innerWidth + PANEL_PADDING * 2;
		int panelHeight = Math.max(HEADER + SLOT * 2, screen.height - MARGIN * 2 - BOTTOM_HEIGHT - GAP);
		int panelX = (screen.width - panelWidth) / 2;
		int panelY = MARGIN;
		int bottomY = panelY + panelHeight + GAP;
		boolean nav = panelWidth >= BOTTOM_PANEL_WIDTH * 2 + GAP;
		int inventoryX = nav ? panelX + panelWidth - BOTTOM_PANEL_WIDTH : (screen.width - BOTTOM_PANEL_WIDTH) / 2;

		// The pages that exist, in order, with the open one always among them.
		List<PageBox> boxes = new ArrayList<>();
		int y = FADE / 2;
		int column = 0;
		int rowHeight = 0;
		for (int page = 0; page < StorageScreens.PAGES; page++) {
			boolean exists = page == current || profile != null && profile.exists(page);
			if (!exists) {
				continue;
			}
			StorageData.Page remembered = profile == null ? null : profile.page(page);
			int rows;
			boolean loaded;
			if (page == current) {
				rows = StorageTracker.pageRows(menu);
				loaded = true;
			} else if (remembered != null) {
				rows = remembered.rows();
				loaded = true;
			} else {
				rows = 1;
				loaded = false;
			}
			int height = PAGE_TITLE + rows * SLOT + PAGE_PADDING * 2;
			boxes.add(new PageBox(page, column * (PAGE_WIDTH + GAP), y, PAGE_WIDTH, height, rows, loaded));
			rowHeight = Math.max(rowHeight, height);
			if (++column == columns) {
				column = 0;
				y += rowHeight + GAP;
				rowHeight = 0;
			}
		}
		int contentHeight = y + rowHeight + FADE / 2;

		SCROLL.setBounds(panelX + PANEL_PADDING, panelY + HEADER, innerWidth, panelHeight - HEADER - PANEL_PADDING / 2);
		SCROLL.setContentHeight(contentHeight);
		Layout next = new Layout(
			panelX, panelY, panelWidth, panelHeight,
			panelX + panelWidth - PANEL_PADDING - SEARCH_WIDTH, panelY + (HEADER - SEARCH_HEIGHT) / 2,
			panelX, bottomY, nav,
			inventoryX, bottomY,
			List.copyOf(boxes), contentHeight, current
		);
		layout = next;

		// A newly opened page scrolls into view.
		if (current != lastCurrentPage) {
			lastCurrentPage = current;
			openingPage = -1;
			PageBox box = next.box(current);
			if (box != null) {
				int top = box.y() - FADE;
				int bottom = box.y() + box.height() + FADE;
				if (top < SCROLL.target() || bottom > SCROLL.target() + SCROLL.height()) {
					SCROLL.scrollTo(top);
				}
			}
		}
		placeSlots(screen, next);
	}

	private static void placeSlots(ContainerScreen screen, Layout layout) {
		ChestMenu menu = menu(screen);
		PageBox current = layout.box(layout.currentPage());
		int rows = StorageTracker.pageRows(menu);
		for (Slot slot : menu.slots) {
			int x = HIDDEN;
			int y = HIDDEN;
			if (slot.container instanceof Inventory) {
				int index = slot.getContainerSlot();
				int left = layout.inventoryX() + BOTTOM_PADDING + 1;
				int top = layout.inventoryY() + BOTTOM_PADDING + LABEL + 1;
				if (index >= 0 && index < 9) {
					x = left + index * SLOT;
					y = top + 3 * SLOT + 4;
				} else if (index >= 9 && index < 36) {
					x = left + (index - 9) % 9 * SLOT;
					y = top + (index - 9) / 9 * SLOT;
				}
			} else if (current != null && slot.index >= 9 && slot.index < 9 + rows * 9) {
				int cell = slot.index - 9;
				x = SCROLL.x() + current.x() + PAGE_PADDING + cell % 9 * SLOT + 1;
				y = SCROLL.y() + current.y() - SCROLL.offset() + PAGE_PADDING + PAGE_TITLE + cell / 9 * SLOT + 1;
			}
			slot.x = x;
			slot.y = y;
		}
	}

	/** Whether the chest slot is one of the open page's, which scroll with it and are cut off at the edges. */
	public static boolean isPageSlot(Slot slot) {
		return !(slot.container instanceof Inventory) && slot.x != HIDDEN;
	}

	/** Whether the point is inside the scrolling pages, where page slots can be hovered. */
	public static boolean inPages(double mouseX, double mouseY) {
		return SCROLL.contains(mouseX, mouseY) && mouseX < SCROLL.x() + SCROLL.contentWidth();
	}

	public static void beginPageSlotClip(GuiGraphicsExtractor context) {
		context.enableScissor(SCROLL.x(), SCROLL.y(), SCROLL.x() + SCROLL.contentWidth(), SCROLL.y() + SCROLL.height());
	}

	/** Whether the point is on the overlay, so a click there isn't a click outside the chest (which drops the held item). */
	public static boolean inside(double mouseX, double mouseY) {
		Layout layout = StorageOverlay.layout;
		if (layout == null) {
			return false;
		}
		return contains(mouseX, mouseY, layout.panelX(), layout.panelY(), layout.panelWidth(), layout.panelHeight())
			|| contains(mouseX, mouseY, layout.inventoryX(), layout.inventoryY(), BOTTOM_PANEL_WIDTH, BOTTOM_HEIGHT)
			|| layout.nav() && contains(mouseX, mouseY, layout.navX(), layout.navY(), BOTTOM_PANEL_WIDTH, BOTTOM_HEIGHT);
	}

	// ---- drawing --------------------------------------------------------------------------------

	/** Draws everything but the live slots, which the chest screen draws on top afterwards. */
	public static void render(ContainerScreen screen, GuiGraphicsExtractor context, int mouseX, int mouseY) {
		ANIM.frame();
		layout(screen);
		Layout layout = StorageOverlay.layout;
		Minecraft client = Minecraft.getInstance();
		Font font = client.font;
		UiTheme theme = UiTheme.current();
		UiOpacity.reset();
		StorageData.Profile profile = StorageData.current(client);
		ChestMenu menu = menu(screen);
		boolean liveLoaded = StorageTracker.loaded(menu);

		// The pages panel and its header.
		UiShapes.shadow(context, layout.panelX(), layout.panelY(), layout.panelWidth(), layout.panelHeight(), 12, 14, theme.shadow());
		UiShapes.roundedRect(context, layout.panelX(), layout.panelY(), layout.panelWidth(), layout.panelHeight(), 12, theme.panel());
		UiText.drawCentered(context, font, Component.translatable(EMSkyblockTexts.STORAGE_TITLE), UiText.Size.BOLD, layout.panelX() + PANEL_PADDING + 2, layout.panelY() + HEADER / 2, theme.text());
		drawSearch(context, font, theme, layout);

		SCROLL.animate(ANIM, "storage-scroll", mouseX, mouseY);
		String query = SEARCH.text().strip().toLowerCase(Locale.ROOT);
		ItemStack hovered = ItemStack.EMPTY;
		SCROLL.begin(context);
		if (layout.pages().isEmpty()) {
			UiText.drawCentered(context, font, Component.translatable(EMSkyblockTexts.STORAGE_EMPTY), UiText.Size.BODY, SCROLL.x() + 4, SCROLL.y() + 20, theme.muted());
		}
		boolean mouseInPages = inPages(mouseX, mouseY);
		for (PageBox box : layout.pages()) {
			int x = SCROLL.x() + box.x();
			int y = SCROLL.y() + box.y() - SCROLL.offset();
			if (y + box.height() < SCROLL.y() || y > SCROLL.y() + SCROLL.height()) {
				continue;
			}
			boolean current = box.page() == layout.currentPage();
			boolean hover = mouseInPages && !current && contains(mouseX, mouseY, x, y, box.width(), box.height());
			int border = current ? theme.accent() : box.page() == openingPage ? UiTheme.fade(theme.accent(), 0.6F) : hover ? theme.line() : theme.border();
			UiShapes.borderedRect(context, x, y, box.width(), box.height(), 8, UiTheme.mix(theme.surface(), theme.surfaceHover(), hover ? 1.0F : 0.0F), border);
			UiText.drawCentered(context, font, pageName(box.page()), UiText.Size.LABEL, x + PAGE_PADDING + 1, y + PAGE_PADDING + PAGE_TITLE / 2 - 1, current ? theme.text() : theme.textSecondary());
			int gridX = x + PAGE_PADDING;
			int gridY = y + PAGE_PADDING + PAGE_TITLE;
			if (!box.loaded()) {
				UiShapes.roundedRect(context, gridX, gridY, SLOT * 9, SLOT, 4, theme.segmentBackground());
				UiText.drawCentered(context, font, Component.translatable(EMSkyblockTexts.STORAGE_NOT_LOADED), UiText.Size.SMALL, gridX + 6, gridY + SLOT / 2, theme.muted());
				continue;
			}
			StorageData.Page remembered = profile == null ? null : profile.page(box.page());
			for (int cell = 0; cell < box.rows() * 9; cell++) {
				int cellX = gridX + cell % 9 * SLOT;
				int cellY = gridY + cell / 9 * SLOT;
				context.fill(cellX, cellY, cellX + SLOT, cellY + SLOT, theme.segmentBackground());
				context.fill(cellX + 1, cellY + 1, cellX + SLOT - 1, cellY + SLOT - 1, UiTheme.mix(theme.segmentBackground(), theme.surfaceAlt(), 0.5F));
				// The open page's items are the chest's own, drawn by the screen, unless they haven't arrived yet.
				ItemStack stack = current && liveLoaded ? menu.getSlot(9 + cell).getItem() : remembered == null ? ItemStack.EMPTY : remembered.item(cell);
				boolean match = !query.isEmpty() && !stack.isEmpty() && matches(stack, query);
				if (match) {
					context.fill(cellX + 1, cellY + 1, cellX + SLOT - 1, cellY + SLOT - 1, UiTheme.fade(theme.accent(), 0.55F));
				}
				if (!(current && liveLoaded) && !stack.isEmpty()) {
					RarityHighlight.draw(context, stack, cellX + 1, cellY + 1, RarityHighlight.Place.STORAGE);
					context.item(stack, cellX + 1, cellY + 1);
					context.itemDecorations(font, stack, cellX + 1, cellY + 1);
					if (!current && mouseInPages && contains(mouseX, mouseY, cellX, cellY, SLOT, SLOT)) {
						hovered = stack;
					}
				}
				if (!query.isEmpty() && !match && !stack.isEmpty() && !(current && liveLoaded)) {
					context.fill(cellX + 1, cellY + 1, cellX + SLOT - 1, cellY + SLOT - 1, 0xA0101413);
				}
			}
		}
		SCROLL.end(context, theme.panel(), FADE, UiTheme.fade(theme.text(), 0.25F), UiTheme.fade(theme.text(), 0.45F));

		drawInventoryPanel(context, font, theme, layout);
		if (layout.nav()) {
			int navHover = drawNav(context, font, theme, layout, profile, mouseX, mouseY);
			if (navHover >= 0) {
				context.setTooltipForNextFrame(pageName(navHover), mouseX, mouseY);
			}
		}
		if (!hovered.isEmpty() && menu.getCarried().isEmpty()) {
			context.setTooltipForNextFrame(font, hovered, mouseX, mouseY);
		}
	}

	/** Dims the open page's items that don't match the search; drawn over the live slots. */
	public static void renderAfterSlots(ContainerScreen screen, GuiGraphicsExtractor context) {
		Layout layout = StorageOverlay.layout;
		String query = SEARCH.text().strip().toLowerCase(Locale.ROOT);
		if (layout == null || query.isEmpty()) {
			return;
		}
		beginPageSlotClip(context);
		for (Slot slot : menu(screen).slots) {
			if (isPageSlot(slot) && !slot.getItem().isEmpty() && !matches(slot.getItem(), query)) {
				context.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xA0101413);
			}
		}
		context.disableScissor();
	}

	private static void drawSearch(GuiGraphicsExtractor context, Font font, UiTheme theme, Layout layout) {
		int x = layout.searchX();
		int y = layout.searchY();
		UiShapes.borderedRect(context, x, y, SEARCH_WIDTH, SEARCH_HEIGHT, 9, theme.surface(), SEARCH.focused() ? theme.accent() : theme.border());
		UiIcons.draw(context, HubIcons.SEARCH, x + 7, y + SEARCH_HEIGHT / 2 - 4, 9, theme.textSecondary());
		SEARCH.draw(context, font, theme, x + 20, y + SEARCH_HEIGHT / 2, SEARCH_WIDTH - 26, Component.translatable(EMSkyblockTexts.STORAGE_SEARCH));
	}

	private static void drawInventoryPanel(GuiGraphicsExtractor context, Font font, UiTheme theme, Layout layout) {
		int x = layout.inventoryX();
		int y = layout.inventoryY();
		UiShapes.shadow(context, x, y, BOTTOM_PANEL_WIDTH, BOTTOM_HEIGHT, 10, 12, theme.shadow());
		UiShapes.roundedRect(context, x, y, BOTTOM_PANEL_WIDTH, BOTTOM_HEIGHT, 10, theme.panel());
		UiText.drawCentered(context, font, Component.translatable(EMSkyblockTexts.STORAGE_INVENTORY), UiText.Size.LABEL, x + BOTTOM_PADDING + 1, y + BOTTOM_PADDING + LABEL / 2 - 1, theme.textSecondary());
		int top = y + BOTTOM_PADDING + LABEL;
		for (int row = 0; row < 4; row++) {
			int rowY = top + row * SLOT + (row == 3 ? 4 : 0);
			for (int col = 0; col < 9; col++) {
				int cellX = x + BOTTOM_PADDING + col * SLOT;
				context.fill(cellX, rowY, cellX + SLOT, rowY + SLOT, theme.segmentBackground());
				context.fill(cellX + 1, rowY + 1, cellX + SLOT - 1, rowY + SLOT - 1, UiTheme.mix(theme.segmentBackground(), theme.surfaceAlt(), 0.5F));
			}
		}
	}

	/** The page buttons: ender chest pages in one row, backpacks in two. Returns the hovered page, or -1. */
	private static int drawNav(GuiGraphicsExtractor context, Font font, UiTheme theme, Layout layout, StorageData.@Nullable Profile profile, int mouseX, int mouseY) {
		int x = layout.navX();
		int y = layout.navY();
		UiShapes.shadow(context, x, y, BOTTOM_PANEL_WIDTH, BOTTOM_HEIGHT, 10, 12, theme.shadow());
		UiShapes.roundedRect(context, x, y, BOTTOM_PANEL_WIDTH, BOTTOM_HEIGHT, 10, theme.panel());
		int hovered = -1;
		UiText.drawCentered(context, font, Component.translatable(EMSkyblockTexts.STORAGE_ENDER_CHEST), UiText.Size.LABEL, x + BOTTOM_PADDING + 1, y + BOTTOM_PADDING + LABEL / 2 - 1, theme.textSecondary());
		UiText.drawCentered(context, font, Component.translatable(EMSkyblockTexts.STORAGE_BACKPACKS), UiText.Size.LABEL, x + BOTTOM_PADDING + 1, navBackpackLabelY(layout) + LABEL / 2 - 1, theme.textSecondary());
		for (int page = 0; page < StorageScreens.PAGES; page++) {
			int cellX = navCellX(layout, page);
			int cellY = navCellY(layout, page);
			boolean exists = page == layout.currentPage() || profile != null && profile.exists(page);
			boolean current = page == layout.currentPage();
			boolean hover = exists && contains(mouseX, mouseY, cellX, cellY, SLOT, SLOT);
			int background = current ? UiTheme.fade(theme.accent(), 0.45F) : hover ? theme.surfaceHover() : theme.segmentBackground();
			UiShapes.roundedRect(context, cellX, cellY, SLOT, SLOT, 4, exists ? background : UiTheme.fade(theme.segmentBackground(), 0.4F));
			if (exists) {
				ItemStack icon = profile == null ? ItemStack.EMPTY : profile.icon(page);
				if (icon.isEmpty()) {
					icon = new ItemStack(StorageScreens.isEnderChest(page) ? Items.ENDER_CHEST : Items.CHEST);
				}
				context.item(icon, cellX + 1, cellY + 1);
			}
			if (hover) {
				hovered = page;
			}
		}
		return hovered;
	}

	private static int navBackpackLabelY(Layout layout) {
		return layout.navY() + BOTTOM_PADDING + LABEL + SLOT + 4;
	}

	private static int navCellX(Layout layout, int page) {
		int column = StorageScreens.isEnderChest(page) ? page : (page - StorageScreens.ENDER_CHEST_PAGES) % 9;
		return layout.navX() + BOTTOM_PADDING + column * SLOT;
	}

	private static int navCellY(Layout layout, int page) {
		if (StorageScreens.isEnderChest(page)) {
			return layout.navY() + BOTTOM_PADDING + LABEL;
		}
		int row = (page - StorageScreens.ENDER_CHEST_PAGES) / 9;
		return navBackpackLabelY(layout) + LABEL + row * SLOT;
	}

	private static Component pageName(int page) {
		return StorageScreens.isEnderChest(page)
			? Component.translatable(EMSkyblockTexts.STORAGE_PAGE_ENDER_CHEST, StorageScreens.number(page))
			: Component.translatable(EMSkyblockTexts.STORAGE_PAGE_BACKPACK, StorageScreens.number(page));
	}

	/** Whether the item's name or lore contains the search, ignoring case and formatting. */
	static boolean matches(ItemStack stack, String query) {
		if (stack.isEmpty()) {
			return false;
		}
		if (SEARCH_TEXT.size() > 4096) {
			SEARCH_TEXT.clear();
		}
		String text = SEARCH_TEXT.computeIfAbsent(stack, item -> {
			StringBuilder builder = new StringBuilder(item.getHoverName().getString());
			for (Component line : item.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
				builder.append('\n').append(line.getString());
			}
			String plain = ChatFormatting.stripFormatting(builder.toString());
			return plain == null ? "" : plain.toLowerCase(Locale.ROOT);
		});
		return text.contains(query);
	}

	// ---- input ----------------------------------------------------------------------------------

	/** A click on the overlay; returns true when the overlay used it, false to let the chest screen handle it. */
	public static boolean mouseClicked(ContainerScreen screen, MouseButtonEvent click) {
		Layout layout = StorageOverlay.layout;
		if (layout == null) {
			return false;
		}
		double mouseX = click.x();
		double mouseY = click.y();
		boolean onSearch = contains(mouseX, mouseY, layout.searchX(), layout.searchY(), SEARCH_WIDTH, SEARCH_HEIGHT);
		SEARCH.setFocused(onSearch);
		if (onSearch) {
			if (click.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
				SEARCH.setText("");
			}
			SEARCH.click(Minecraft.getInstance().font, mouseX, click.hasShiftDown());
			return true;
		}
		if (click.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return false;
		}
		if (SCROLL.mouseClicked(mouseX, mouseY)) {
			return true;
		}
		if (inPages(mouseX, mouseY)) {
			for (PageBox box : layout.pages()) {
				int x = SCROLL.x() + box.x();
				int y = SCROLL.y() + box.y() - SCROLL.offset();
				if (box.page() != layout.currentPage() && contains(mouseX, mouseY, x, y, box.width(), box.height())) {
					open(box.page());
					return true;
				}
			}
			return false;
		}
		if (layout.nav() && contains(mouseX, mouseY, layout.navX(), layout.navY(), BOTTOM_PANEL_WIDTH, BOTTOM_HEIGHT)) {
			StorageData.Profile profile = StorageData.current(Minecraft.getInstance());
			for (int page = 0; page < StorageScreens.PAGES; page++) {
				boolean exists = profile != null && profile.exists(page);
				if (exists && page != layout.currentPage() && contains(mouseX, mouseY, navCellX(layout, page), navCellY(layout, page), SLOT, SLOT)) {
					open(page);
					return true;
				}
			}
			return true;
		}
		return false;
	}

	public static boolean mouseDragged(MouseButtonEvent click) {
		return SCROLL.dragging() && SCROLL.mouseDragged(click.y());
	}

	public static boolean mouseReleased() {
		return SCROLL.dragging() && SCROLL.mouseReleased();
	}

	public static boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		return SCROLL.scroll(mouseX, mouseY, amount);
	}

	/** Keys go to the search while it's focused; Ctrl+F focuses it. Returns true when the overlay used the key. */
	public static boolean keyPressed(KeyEvent input) {
		if (SEARCH.focused()) {
			if (input.isEscape() || input.key() == InputConstants.KEY_RETURN) {
				SEARCH.setFocused(false);
				return true;
			}
			SEARCH.keyPressed(input, SEARCH_TEXT::clear);
			// Every other key stays in the search, so typing "e" doesn't close the screen.
			return true;
		}
		if (input.hasControlDown() && input.key() == InputConstants.KEY_F) {
			SEARCH.setFocused(true);
			return true;
		}
		return false;
	}

	public static boolean charTyped(CharacterEvent input) {
		return SEARCH.focused() && SEARCH.charTyped(input, () -> {
		});
	}

	/** The screen closed: stop asking for text input, keep the search and scroll for next time. */
	public static void removed() {
		SEARCH.setFocused(false);
	}

	private static void open(int page) {
		long now = System.currentTimeMillis();
		Minecraft client = Minecraft.getInstance();
		if (now - lastOpenMillis < OPEN_COOLDOWN_MILLIS || client.getConnection() == null) {
			return;
		}
		lastOpenMillis = now;
		openingPage = page;
		client.getConnection().sendCommand(StorageScreens.command(page));
	}

	private static boolean contains(double mouseX, double mouseY, int x, int y, int width, int height) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	// ---- for the dev checks ---------------------------------------------------------------------

	/** Where page {@code page}'s box is on screen, or null when it isn't laid out. */
	static int @Nullable [] pageBoxOnScreen(int page) {
		Layout layout = StorageOverlay.layout;
		PageBox box = layout == null ? null : layout.box(page);
		return box == null ? null : new int[] {SCROLL.x() + box.x(), SCROLL.y() + box.y() - SCROLL.offset(), box.width(), box.height()};
	}

	static void scrollToTopForChecks() {
		SCROLL.jumpTo(0);
	}

	static void setSearchForChecks(String text) {
		SEARCH.setText(text);
		SEARCH_TEXT.clear();
	}

	static void resetForChecks() {
		SCROLL.reset();
		lastCurrentPage = -1;
		lastOpenMillis = 0;
		openingPage = -1;
		setSearchForChecks("");
	}
}
