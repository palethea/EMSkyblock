package net.emskyblock.client.skyblock.storage;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.gui.hub.HubIcons;
import net.emskyblock.client.gui.ui.UiAnim;
import net.emskyblock.client.gui.ui.UiIcons;
import net.emskyblock.client.gui.ui.UiOpacity;
import net.emskyblock.client.gui.ui.UiScrollArea;
import net.emskyblock.client.gui.ui.UiShapes;
import net.emskyblock.client.gui.ui.UiStyle;
import net.emskyblock.client.gui.ui.UiText;
import net.emskyblock.client.gui.ui.UiTextField;
import net.emskyblock.client.gui.ui.UiTheme;
import net.emskyblock.client.mixin.GuiGraphicsAccessor;
import net.emskyblock.client.skyblock.item.Rarity;
import net.emskyblock.client.skyblock.item.RarityHighlight;
import net.emskyblock.client.util.EMSkyblockTexts;
import net.emskyblock.client.versioned.VersionedFabric;
import net.emskyblock.client.versioned.VersionedTextures;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

/**
 * The storage overlay: while {@code /storage}, an ender chest page or a backpack is open, the chest screen draws
 * this instead of its own background. Every remembered page is shown in a scrolling grid, the open page among them.
 *
 * <p>The open page stays the real chest: its slots are moved to where the page is drawn, and the player
 * inventory's slots to the inventory panel, so clicking, shift-clicking, dragging and number keys all work as
 * normal. The other pages are pictures from {@link StorageData}; clicking one opens it.
 *
 * <p>The overlay's state (scroll, search) is kept across the screens Hypixel opens for each page, so moving
 * between pages doesn't jump.
 */
public final class StorageOverlay {
	// ----------
	// Inventory layout modes
	// Description: Three user-selectable layouts controlling player inventory size/placement and where the Ender Chest/Backpacks quick-jump bar sits.
	// ----------
	public enum InventoryLayout {
		CENTERED_LARGE,
		CENTERED_COMPACT,
		SIDE_BY_SIDE;

		public String labelKey() {
			return "emskyblock.option.storage.layout." + name().toLowerCase(Locale.ROOT);
		}

		public static InventoryLayout byName(@Nullable String name) {
			for (InventoryLayout value : values()) {
				if (value.name().equals(name)) {
					return value;
				}
			}
			return CENTERED_LARGE;
		}
	}

	// ----------
	// Split storage modes
	// Description: Controls whether Ender Chest pages and Backpacks appear together, separated into labeled sections, or split into switchable tabs.
	// ----------
	public enum SplitMode {
		OFF,
		SECTIONS,
		TABS;

		public String labelKey() {
			return "emskyblock.option.storage.split." + name().toLowerCase(Locale.ROOT);
		}

		public static SplitMode byName(@Nullable String name) {
			for (SplitMode value : values()) {
				if (value.name().equals(name)) {
					return value;
				}
			}
			return OFF;
		}
	}

	private static final int SLOT = 18;
	private static final int MEDIUM_INV_SLOT = 22;
	private static final int LARGE_INV_SLOT = 24;
	private static final int GRID_COLUMNS = 9;
	private static final int GRID_WIDTH = SLOT * GRID_COLUMNS;
	private static final int GRID_MAX_ROWS = 6;
	private static final int GRID_TEXTURE_HEIGHT = SLOT * GRID_MAX_ROWS;
	private static final int PAGE_PADDING = 5;
	private static final int PAGE_TITLE = 13;
	private static final int PAGE_WIDTH = GRID_WIDTH + PAGE_PADDING * 2;
	private static final int GAP = 6;
	private static final int MARGIN = 8;
	private static final int PANEL_PADDING = 10;
	private static final int HEADER = 28;
	private static final int SECOND_HEADER_HEIGHT = 22;
	private static final int SECTION_HEADER = 16;
	private static final int SECTION_DIVIDER_GAP = 8;
	private static final int SEARCH_WIDTH = 150;
	private static final int SEARCH_HEIGHT = 18;
	private static final int TOGGLE_HEIGHT = 18;
	private static final int TAB_HEIGHT = 18;
	private static final int BOTTOM_PADDING = 8;
	private static final int LABEL = 12;
	private static final int BOTTOM_HEIGHT = BOTTOM_PADDING * 2 + LABEL + SLOT * 4 + 4;
	private static final int BOTTOM_PANEL_WIDTH = GRID_WIDTH + BOTTOM_PADDING * 2;
	private static final int RAIL_COLUMNS = 3;
	private static final int RAIL_PADDING = 7;
	private static final int RAIL_WIDTH = SLOT * RAIL_COLUMNS + RAIL_PADDING * 2;
	private static final int RAIL_SECTION_GAP = 6;
	private static final int RAIL_HEIGHT = RAIL_PADDING * 2 + LABEL * 2 + SLOT * 9 + RAIL_SECTION_GAP;
	private static final int FADE = 8;
	private static final int HIDDEN = -10000;
	private static final int DIM_OVERLAY_COLOR = 0xA0101413;
	/** Opening pages faster than this would send Hypixel commands it ignores. */
	private static final long OPEN_COOLDOWN_MILLIS = 300L;

	private static final String EMUTILS_SEARCH_BOX_CLASS = "net.emutils.client.emutils.inventory.InventorySearch$SearchBox";
	private static final String EMUTILS_SEARCH_CLASS = "net.emutils.client.emutils.inventory.InventorySearch";

	private static final Object TEXT_OWNER = new Object();
	private static final UiAnim ANIM = new UiAnim();
	private static final UiScrollArea SCROLL = new UiScrollArea();
	private static final UiTextField SEARCH = new UiTextField(TEXT_OWNER, 48);
	private static final Map<ItemStack, String> SEARCH_TEXT = new IdentityHashMap<>();
	private static final Identifier STONE_MODEL = Identifier.withDefaultNamespace("stone");

	// Static labels & fallback icons cached once instead of allocated every frame.
	private static final Component TITLE_TEXT = Component.translatable(EMSkyblockTexts.STORAGE_TITLE);
	private static final Component EMPTY_TEXT = Component.translatable(EMSkyblockTexts.STORAGE_EMPTY);
	private static final Component NOT_LOADED_TEXT = Component.translatable(EMSkyblockTexts.STORAGE_NOT_LOADED);
	private static final Component SEARCH_PLACEHOLDER = Component.translatable(EMSkyblockTexts.STORAGE_SEARCH);
	private static final Component INVENTORY_TEXT = Component.translatable(EMSkyblockTexts.STORAGE_INVENTORY);
	private static final Component ENDER_CHEST_TEXT = Component.translatable(EMSkyblockTexts.STORAGE_ENDER_CHEST);
	private static final Component BACKPACKS_TEXT = Component.translatable(EMSkyblockTexts.STORAGE_BACKPACKS);
	private static final Component NORMAL_VIEW_TEXT = Component.translatable(EMSkyblockTexts.STORAGE_NORMAL_VIEW);
	private static final Component OVERLAY_VIEW_TEXT = Component.translatable(EMSkyblockTexts.STORAGE_OVERLAY_VIEW);
	private static final Component[] PAGE_NAMES = createPageNames();
	private static @Nullable ItemStack enderChestIcon;
	private static @Nullable ItemStack chestIcon;

	// ----------
	// Normal/Storage view toggle and vanilla slot restoration
	// Description: Lets players temporarily switch to the vanilla chest screen and back, saving original ChestMenu slot coordinates so Normal view stays pixel-exact.
	// ----------
	private static boolean normalViewOverride;
	private static boolean backpacksTab;
	private static final Map<ChestMenu, int[]> ORIGINAL_SLOTS = new WeakHashMap<>();

	// ----------
	// EMUtils InventorySearch suppression
	// Description: Detaches EMUtils's duplicate container search bar while the Storage Overlay is active so only Search storage appears and Ctrl+F only focuses one box.
	// ----------
	private static boolean emutilsLookupDone;
	private static @Nullable Method emutilsDetachMethod;
	private static @Nullable ContainerScreen suppressedSearchScreen;
	private static int suppressedWidgetsSize = -1;

	// ----------
	// Cached page metadata and static item render states
	// Description: Caches per-page rarity colors, search bitmasks, and non-animated TrackingItemStackRenderStates so scrolling avoids per-frame model resolution and enchanted-glint GPU render passes.
	// ----------
	private static final Map<StorageData.Page, PageCache> PAGE_CACHES = new WeakHashMap<>();
	private static final Map<ItemStack, CachedIcon> NAV_ICON_STATES = new IdentityHashMap<>();
	private static @Nullable ItemModel cachedModelSentinel;
	private static @Nullable ClientLevel cachedLevel;

	// ----------
	// Baked slot-grid and nav-cell textures
	// Description: Replaces hundreds of per-cell fills and nine-slice blits with crisp baked slot-grid textures (for 18px storage cells and larger 22px/24px inventory cells) and a cached 18x18 rounded nav-cell mask.
	// ----------
	private static @Nullable Identifier slotGridTexture;
	private static int slotGridBorderKey;
	private static int slotGridInnerKey;
	private static @Nullable Identifier invGridTexture;
	private static int invGridCellKey = -1;
	private static int invGridBorderKey;
	private static int invGridInnerKey;
	private static @Nullable Identifier navCellTexture;
	private static int navCellRadiusKey = -1;
	private static int navCellScaleKey = -1;
	private static int navCellTexSize;
	private static int textureGeneration;

	// Layout cache keys so scrolling reuses the existing Layout instead of rebuilding PageBox lists every frame.
	private static @Nullable Layout layout;
	private static int layoutScreenW = -1;
	private static int layoutScreenH = -1;
	private static int layoutColumns = -1;
	private static @Nullable InventoryLayout layoutMode;
	private static @Nullable SplitMode layoutSplit;
	private static boolean layoutBackpacksTab;
	private static int layoutCurrent = Integer.MIN_VALUE;
	private static int layoutCurrentRows = -1;
	private static StorageData.@Nullable Profile layoutProfile;
	private static int layoutProfileRevision = -1;
	private static int layoutTextVersion = -1;

	private static int lastCurrentPage = -1;
	private static long lastOpenMillis;
	private static int openingPage = -1;
	private static String lastRawQuery = "";
	private static String cachedNormalizedQuery = "";
	private static ItemStack lastHoveredItem = ItemStack.EMPTY;

	/** Reusable list of visible pages for the current frame. */
	private static final List<VisiblePage> VISIBLE_PAGES = new ArrayList<>(StorageScreens.PAGES);

	/** Where one page is drawn, in content coordinates (before scrolling). */
	private record PageBox(int page, int x, int y, int width, int height, int rows, boolean loaded) {
	}

	/** A labeled section divider in {@link SplitMode#SECTIONS} mode, in content coordinates. */
	private record SectionHeader(Component label, int y, boolean divider) {
	}

	/** Everything's position for one frame. */
	private record Layout(
		int panelX, int panelY, int panelWidth, int panelHeight,
		boolean showTitle,
		boolean showTabs, int tabsX, int tabsY, int ecTabWidth, int bpTabWidth,
		int toggleX, int toggleY, int toggleWidth,
		int searchX, int searchY, int searchWidth,
		int navX, int navY, int navWidth, int navHeight, int navGridX, int navCols, boolean nav,
		int inventoryX, int inventoryY, int inventoryWidth, int inventoryHeight,
		int invGridX, int invGridY, int invCellSize, int invHotbarGap, float invItemScale,
		ScreenRectangle scrollScissor,
		List<SectionHeader> sections,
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

	/** One page currently intersecting the scroll viewport, with row-level visibility bounds. */
	private static final class VisiblePage {
		PageBox box;
		int x;
		int y;
		int gridX;
		int gridY;
		int firstRow;
		int lastRow;
		boolean current;
		boolean hover;
		StorageData.@Nullable Page remembered;
		@Nullable PageCache cache;
	}

	/**
	 * Static item render state for closed storage previews: preserves visual enchantment glint in the
	 * atlas without marking the slot animated (which would otherwise evict and re-render every enchanted
	 * item in its own GPU render pass every frame).
	 */
	private static final class StaticItemRenderState extends TrackingItemStackRenderState {
		private @Nullable Object cachedIdentity;

		@Override
		public boolean isAnimated() {
			return false;
		}

		@Override
		public Object getModelIdentity() {
			Object id = cachedIdentity;
			if (id == null) {
				id = super.getModelIdentity();
				cachedIdentity = id;
			}
			return id;
		}
	}

	private static final class CachedIcon {
		StaticItemRenderState state;
		boolean skinPending;

		private CachedIcon(StaticItemRenderState state, boolean skinPending) {
			this.state = state;
			this.skinPending = skinPending;
		}
	}

	/** Lazily computed per-page render metadata tied to one immutable {@link StorageData.Page} snapshot. */
	private static final class PageCache {
		private final StorageData.Page page;
		private final int slotCount;
		private final long nonEmptyMask;
		private final long decoratedMask;
		private int @Nullable [] rarityColors;
		private @Nullable String @Nullable [] searchTexts;
		private @Nullable String lastQuery;
		private long matchMask;
		private final @Nullable StaticItemRenderState[] itemStates;
		private long pendingSkinMask;

		private PageCache(StorageData.Page page) {
			this.page = page;
			this.slotCount = Math.min(64, page.rows() * GRID_COLUMNS);
			long nonEmpty = 0L;
			long decorated = 0L;
			for (int i = 0; i < slotCount; i++) {
				ItemStack stack = page.item(i);
				if (!stack.isEmpty()) {
					long bit = 1L << i;
					nonEmpty |= bit;
					if (stack.getCount() > 1 || stack.isBarVisible()) {
						decorated |= bit;
					}
				}
			}
			this.nonEmptyMask = nonEmpty;
			this.decoratedMask = decorated;
			this.itemStates = new StaticItemRenderState[slotCount];
		}

		private int[] rarityColors() {
			int[] colors = rarityColors;
			if (colors != null) {
				return colors;
			}
			colors = new int[slotCount];
			long mask = nonEmptyMask;
			while (mask != 0L) {
				int cell = Long.numberOfTrailingZeros(mask);
				mask &= mask - 1L;
				Rarity rarity = RarityHighlight.rarity(page.item(cell));
				if (rarity != null) {
					colors[cell] = rarity.color() | 0xFF000000;
				}
			}
			rarityColors = colors;
			return colors;
		}

		private long matchMask(String query) {
			if (query.isEmpty()) {
				return 0L;
			}
			if (query.equals(lastQuery)) {
				return matchMask;
			}
			@Nullable String[] texts = searchTexts;
			if (texts == null) {
				texts = new String[slotCount];
				long mask = nonEmptyMask;
				while (mask != 0L) {
					int cell = Long.numberOfTrailingZeros(mask);
					mask &= mask - 1L;
					texts[cell] = searchText(page.item(cell));
				}
				searchTexts = texts;
			}
			long matched = 0L;
			long mask = nonEmptyMask;
			while (mask != 0L) {
				int cell = Long.numberOfTrailingZeros(mask);
				mask &= mask - 1L;
				String text = texts[cell];
				if (text != null && text.contains(query)) {
					matched |= 1L << cell;
				}
			}
			lastQuery = query;
			matchMask = matched;
			return matched;
		}

		private @Nullable StaticItemRenderState itemState(Minecraft client, int cell) {
			long bit = 1L << cell;
			StaticItemRenderState state = itemStates[cell];
			if (state != null) {
				if ((pendingSkinMask & bit) == 0L) {
					return state;
				}
				ItemStack stack = page.item(cell);
				ResolvableProfile profile = stack.get(DataComponents.PROFILE);
				if (profile != null && !client.playerSkinRenderCache().lookup(profile).isDone()) {
					return state;
				}
				pendingSkinMask &= ~bit;
			}
			ItemStack stack = page.item(cell);
			if (stack.isEmpty()) {
				return null;
			}
			ResolvableProfile profile = stack.get(DataComponents.PROFILE);
			if (profile != null && !client.playerSkinRenderCache().lookup(profile).isDone()) {
				pendingSkinMask |= bit;
			}
			StaticItemRenderState resolved = resolveStaticState(client, stack);
			itemStates[cell] = resolved;
			return resolved;
		}
	}

	private StorageOverlay() {
	}

	private static Component[] createPageNames() {
		Component[] names = new Component[StorageScreens.PAGES];
		for (int page = 0; page < StorageScreens.PAGES; page++) {
			names[page] = StorageScreens.isEnderChest(page)
				? Component.translatable(EMSkyblockTexts.STORAGE_PAGE_ENDER_CHEST, StorageScreens.number(page))
				: Component.translatable(EMSkyblockTexts.STORAGE_PAGE_BACKPACK, StorageScreens.number(page));
		}
		return names;
	}

	/** Whether this screen is a SkyBlock storage screen eligible for the overlay while the feature is enabled. */
	private static boolean eligible(Object screen) {
		return screen instanceof ContainerScreen container
			&& EMSkyblockClient.config() != null
			&& EMSkyblockClient.config().storageOverlay()
			&& StorageTracker.storageScreen(Minecraft.getInstance()) == container;
	}

	/** Whether the overlay replaces this screen: it's a storage screen in SkyBlock, enabled, and not toggled to Normal view. */
	public static boolean active(Object screen) {
		return !normalViewOverride && eligible(screen);
	}

	/** Whether this vanilla storage screen should show the "Storage view" button to jump back into the overlay. */
	public static boolean canShowNormalToggle(Object screen) {
		return normalViewOverride && eligible(screen);
	}

	/** Resets the temporary Normal view override once the player closes out of all menus. */
	static void clearNormalViewOverride() {
		normalViewOverride = false;
	}

	private static ChestMenu menu(ContainerScreen screen) {
		return screen.getMenu();
	}

	// ---- external search suppression ------------------------------------------------------------

	/** Removes EMUtils's container search box while the storage overlay is active so there is only one search field. */
	public static void suppressExternalSearch(ContainerScreen screen) {
		List<AbstractWidget> widgets = VersionedFabric.screenWidgets(screen);
		int size = widgets.size();
		if (suppressedSearchScreen == screen && suppressedWidgetsSize == size) {
			return;
		}
		boolean removed = false;
		for (int i = widgets.size() - 1; i >= 0; i--) {
			AbstractWidget widget = widgets.get(i);
			if (widget.getClass().getName().equals(EMUTILS_SEARCH_BOX_CLASS)) {
				if (screen.getFocused() == widget) {
					screen.setFocused(null);
				}
				widgets.remove(i);
				removed = true;
			}
		}
		if (removed) {
			detachEmutilsSearch();
		}
		suppressedSearchScreen = screen;
		suppressedWidgetsSize = widgets.size();
	}

	private static void detachEmutilsSearch() {
		if (!emutilsLookupDone) {
			emutilsLookupDone = true;
			if (FabricLoader.getInstance().isModLoaded("emutils")) {
				try {
					emutilsDetachMethod = Class.forName(EMUTILS_SEARCH_CLASS).getMethod("detach");
				} catch (ReflectiveOperationException ignored) {
					emutilsDetachMethod = null;
				}
			}
		}
		if (emutilsDetachMethod != null) {
			try {
				emutilsDetachMethod.invoke(null);
			} catch (ReflectiveOperationException ignored) {
				// Nothing more to do; the widget itself was already removed.
			}
		}
	}

	// ---- view toggle ----------------------------------------------------------------------------

	private static void switchToNormalView(ContainerScreen screen) {
		normalViewOverride = true;
		SEARCH.setFocused(false);
		suppressedSearchScreen = null;
		suppressedWidgetsSize = -1;
		restoreOriginalSlots(menu(screen));
		screen.init(screen.width, screen.height);
	}

	private static void switchToStorageView(ContainerScreen screen) {
		normalViewOverride = false;
		layout = null;
		suppressedSearchScreen = null;
		suppressedWidgetsSize = -1;
		screen.init(screen.width, screen.height);
	}

	private static void snapshotOriginalSlots(ChestMenu menu) {
		if (ORIGINAL_SLOTS.containsKey(menu)) {
			return;
		}
		int count = menu.slots.size();
		int[] coords = new int[count * 2];
		for (int i = 0; i < count; i++) {
			Slot slot = menu.slots.get(i);
			coords[i * 2] = slot.x;
			coords[i * 2 + 1] = slot.y;
		}
		ORIGINAL_SLOTS.put(menu, coords);
	}

	private static void restoreOriginalSlots(ChestMenu menu) {
		int[] coords = ORIGINAL_SLOTS.get(menu);
		if (coords == null) {
			return;
		}
		int count = Math.min(menu.slots.size(), coords.length / 2);
		for (int i = 0; i < count; i++) {
			Slot slot = menu.slots.get(i);
			slot.x = coords[i * 2];
			slot.y = coords[i * 2 + 1];
		}
	}

	private static int normalToggleWidth(Font font) {
		return UiText.width(font, OVERLAY_VIEW_TEXT, UiText.Size.SMALL) + 14;
	}

	private static int normalToggleX(ContainerScreen screen, int leftPos, int imageWidth, int width) {
		int rightX = leftPos + imageWidth + GAP;
		if (rightX + width <= screen.width - 4) {
			return rightX;
		}
		return Math.max(4, leftPos - width - GAP);
	}

	/** Draws the "Storage view" button next to the vanilla chest while toggled into Normal view. */
	public static void renderNormalViewToggle(ContainerScreen screen, GuiGraphicsExtractor context, int leftPos, int topPos, int imageWidth, int mouseX, int mouseY) {
		Font font = Minecraft.getInstance().font;
		UiTheme theme = UiTheme.current();
		UiOpacity.reset();
		int width = normalToggleWidth(font);
		int x = normalToggleX(screen, leftPos, imageWidth, width);
		int y = topPos;
		boolean hover = contains(mouseX, mouseY, x, y, width, TOGGLE_HEIGHT);
		context.nextStratum();
		UiShapes.shadow(context, x, y, width, TOGGLE_HEIGHT, 9, 8, theme.shadow());
		UiShapes.borderedRect(context, x, y, width, TOGGLE_HEIGHT, 9, hover ? theme.surfaceHover() : theme.panel(), hover ? theme.accent() : theme.border());
		UiText.drawCentered(context, font, OVERLAY_VIEW_TEXT, UiText.Size.SMALL, x + 7, y + TOGGLE_HEIGHT / 2, theme.text());
	}

	/** Whether the cursor is over the Normal view's "Storage view" button. */
	public static boolean onNormalViewToggle(ContainerScreen screen, int leftPos, int topPos, int imageWidth, double mouseX, double mouseY) {
		Font font = Minecraft.getInstance().font;
		int width = normalToggleWidth(font);
		int x = normalToggleX(screen, leftPos, imageWidth, width);
		return contains(mouseX, mouseY, x, topPos, width, TOGGLE_HEIGHT);
	}

	/** Handles clicking the "Storage view" button while in Normal view. */
	public static boolean mouseClickedNormalView(ContainerScreen screen, int leftPos, int topPos, int imageWidth, MouseButtonEvent click) {
		if (click.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return false;
		}
		if (onNormalViewToggle(screen, leftPos, topPos, imageWidth, click.x(), click.y())) {
			switchToStorageView(screen);
			return true;
		}
		return false;
	}

	// ---- layout ---------------------------------------------------------------------------------

	private static int columns(int availableWidth) {
		int chosen = EMSkyblockClient.config().storageColumns();
		int fit = Math.max(1, (availableWidth - PANEL_PADDING * 2 - UiScrollArea.GUTTER + GAP) / (PAGE_WIDTH + GAP));
		return Math.clamp(chosen > 0 ? Math.min(chosen, fit) : Math.min(3, fit), 1, 4);
	}

	private static int hotbarGapForCell(int cellSize) {
		return cellSize >= LARGE_INV_SLOT ? 6 : cellSize >= MEDIUM_INV_SLOT ? 5 : 4;
	}

	private static int inventoryPanelWidth(int cellSize) {
		return GRID_COLUMNS * cellSize + BOTTOM_PADDING * 2;
	}

	private static int inventoryPanelHeight(int cellSize) {
		return BOTTOM_PADDING * 2 + LABEL + cellSize * 4 + hotbarGapForCell(cellSize);
	}

	private static float itemScaleForCell(int cellSize) {
		return cellSize <= SLOT ? 1.0F : (cellSize - 2) / 16.0F;
	}

	/** Lays everything out for this screen and puts the chest's slots where they're drawn. */
	public static void layout(ContainerScreen screen) {
		Layout current = ensureLayout(screen);
		placeSlots(screen, current);
	}

	private static Layout ensureLayout(ContainerScreen screen) {
		Minecraft client = Minecraft.getInstance();
		StorageScreens.Kind kind = StorageTracker.kind(screen);
		StorageData.Profile profile = StorageData.current(client);
		int current = kind.page();
		ChestMenu menu = menu(screen);
		int currentRows = current >= 0 ? StorageTracker.pageRows(menu) : 0;
		InventoryLayout mode = EMSkyblockClient.config().storageLayout();
		SplitMode split = EMSkyblockClient.config().storageSplit();
		int chosenCols = EMSkyblockClient.config().storageColumns();
		int revision = profile == null ? 0 : profile.revision();
		int textVersion = UiText.layoutVersion();

		// When opening a different page, auto-select its tab in Tabs mode before computing the layout.
		boolean pageChanged = current != lastCurrentPage;
		if (pageChanged && current >= 0) {
			backpacksTab = !StorageScreens.isEnderChest(current);
		}

		Layout existing = layout;
		if (existing != null
			&& !pageChanged
			&& screen.width == layoutScreenW
			&& screen.height == layoutScreenH
			&& chosenCols == layoutColumns
			&& mode == layoutMode
			&& split == layoutSplit
			&& backpacksTab == layoutBackpacksTab
			&& current == layoutCurrent
			&& currentRows == layoutCurrentRows
			&& profile == layoutProfile
			&& revision == layoutProfileRevision
			&& textVersion == layoutTextVersion) {
			return existing;
		}

		int panelX;
		int panelY = MARGIN;
		int panelWidth;
		int panelHeight;
		int columns;
		int invCellSize;
		int invWidth;
		int invHeight;
		int invX;
		int invY;
		boolean nav;
		int navX = 0;
		int navY = 0;
		int navWidth = 0;
		int navHeight = 0;
		int navGridX = 0;
		int navCols = GRID_COLUMNS;

		int usableWidth = screen.width - MARGIN * 2;
		int usableHeight = screen.height - MARGIN * 2;
		int minPanelWidth = PAGE_WIDTH + PANEL_PADDING * 2 + UiScrollArea.GUTTER;

		if (mode == InventoryLayout.SIDE_BY_SIDE) {
			// Storage gets full height on the left; larger Inventory + Quick-Nav stack in a right-hand dock.
			invCellSize = MEDIUM_INV_SLOT;
			int candidateDockW = inventoryPanelWidth(invCellSize);
			if (usableWidth - GAP - candidateDockW < minPanelWidth) {
				invCellSize = SLOT;
				candidateDockW = BOTTOM_PANEL_WIDTH;
			}
			boolean sideFits = usableWidth - GAP - candidateDockW >= minPanelWidth;
			if (sideFits) {
				int storageAvailW = usableWidth - GAP - candidateDockW;
				columns = columns(storageAvailW);
				int innerWidth = columns * PAGE_WIDTH + (columns - 1) * GAP + UiScrollArea.GUTTER;
				panelWidth = innerWidth + PANEL_PADDING * 2;
				panelHeight = Math.max(HEADER + SLOT * 2, usableHeight);
				int totalW = panelWidth + GAP + candidateDockW;
				panelX = (screen.width - totalW) / 2;

				invWidth = candidateDockW;
				invHeight = inventoryPanelHeight(invCellSize);
				navWidth = candidateDockW;
				navHeight = BOTTOM_HEIGHT;
				nav = invHeight + GAP + navHeight <= usableHeight;
				int dockHeight = nav ? invHeight + GAP + navHeight : invHeight;
				int dockX = panelX + panelWidth + GAP;
				int dockY = Math.max(MARGIN, (screen.height - dockHeight) / 2);
				invX = dockX;
				invY = dockY;
				navX = dockX;
				navY = invY + invHeight + GAP;
				navGridX = navX + (navWidth - GRID_WIDTH) / 2;
				navCols = GRID_COLUMNS;
			} else {
				// Fallback when the window is too narrow for side-by-side: centered compact below.
				invCellSize = SLOT;
				columns = columns(usableWidth);
				int innerWidth = columns * PAGE_WIDTH + (columns - 1) * GAP + UiScrollArea.GUTTER;
				panelWidth = innerWidth + PANEL_PADDING * 2;
				invWidth = BOTTOM_PANEL_WIDTH;
				invHeight = BOTTOM_HEIGHT;
				panelHeight = Math.max(HEADER + SLOT * 2, usableHeight - invHeight - GAP);
				panelX = (screen.width - panelWidth) / 2;
				invX = (screen.width - invWidth) / 2;
				invY = panelY + panelHeight + GAP;
				nav = false;
			}
		} else if (mode == InventoryLayout.CENTERED_COMPACT) {
			// Crisp 1x Inventory dead center below storage, with horizontal Quick-Nav tucked directly against its left edge.
			invCellSize = SLOT;
			invWidth = BOTTOM_PANEL_WIDTH;
			invHeight = BOTTOM_HEIGHT;
			columns = columns(usableWidth);
			int innerWidth = columns * PAGE_WIDTH + (columns - 1) * GAP + UiScrollArea.GUTTER;
			panelWidth = innerWidth + PANEL_PADDING * 2;
			panelHeight = Math.max(HEADER + SLOT * 2, usableHeight - invHeight - GAP);
			panelX = (screen.width - panelWidth) / 2;
			invX = (screen.width - invWidth) / 2;
			invY = panelY + panelHeight + GAP;
			int candidateNavX = invX - GAP - BOTTOM_PANEL_WIDTH;
			nav = candidateNavX >= MARGIN;
			navX = candidateNavX;
			navY = invY;
			navWidth = BOTTOM_PANEL_WIDTH;
			navHeight = BOTTOM_HEIGHT;
			navGridX = navX + BOTTOM_PADDING;
			navCols = GRID_COLUMNS;
		} else {
			// CENTERED_LARGE: 24px-cell Inventory dead center below storage, slim 3-column Quick-Nav rail on the left.
			invCellSize = LARGE_INV_SLOT;
			if (usableHeight - inventoryPanelHeight(invCellSize) - GAP < HEADER + SLOT * 3) {
				invCellSize = MEDIUM_INV_SLOT;
			}
			if (usableHeight - inventoryPanelHeight(invCellSize) - GAP < HEADER + SLOT * 3) {
				invCellSize = SLOT;
			}
			invWidth = inventoryPanelWidth(invCellSize);
			invHeight = inventoryPanelHeight(invCellSize);
			columns = columns(usableWidth);
			int innerWidth = columns * PAGE_WIDTH + (columns - 1) * GAP + UiScrollArea.GUTTER;
			panelWidth = innerWidth + PANEL_PADDING * 2;
			panelHeight = Math.max(HEADER + SLOT * 2, usableHeight - invHeight - GAP);
			panelX = (screen.width - panelWidth) / 2;
			invX = (screen.width - invWidth) / 2;
			invY = panelY + panelHeight + GAP;

			navWidth = RAIL_WIDTH;
			navHeight = RAIL_HEIGHT;
			navCols = RAIL_COLUMNS;
			if (panelX - GAP - navWidth >= MARGIN && navHeight <= usableHeight) {
				// Storage stays centered and the slim rail tucks snugly against its left edge.
				nav = true;
				navX = panelX - GAP - navWidth;
				navY = panelY;
				navGridX = navX + RAIL_PADDING;
			} else if (navWidth + GAP + panelWidth <= usableWidth && navHeight <= usableHeight) {
				// Shift the pair together when side margins are tight so both remain inside the window.
				nav = true;
				navX = (screen.width - (navWidth + GAP + panelWidth)) / 2;
				panelX = navX + navWidth + GAP;
				navY = panelY;
				navGridX = navX + RAIL_PADDING;
			} else if (invX - GAP - BOTTOM_PANEL_WIDTH >= MARGIN) {
				// If the window is too narrow for a side rail, tuck the horizontal quick-nav beside the centered inventory.
				nav = true;
				navWidth = BOTTOM_PANEL_WIDTH;
				navHeight = BOTTOM_HEIGHT;
				navCols = GRID_COLUMNS;
				navX = invX - GAP - navWidth;
				navY = invY + (invHeight - navHeight) / 2;
				navGridX = navX + BOTTOM_PADDING;
			} else {
				nav = false;
			}
		}

		// Header controls: Title, optional [Ender Chest | Backpacks] tabs, [Normal view], and [Search storage].
		Font font = client.font;
		int titleW = UiText.width(font, TITLE_TEXT, UiText.Size.BOLD) + 8;
		int toggleW = UiText.width(font, NORMAL_VIEW_TEXT, UiText.Size.SMALL) + 14;
		boolean showTabs = split == SplitMode.TABS;
		int ecTabW = showTabs ? UiText.width(font, ENDER_CHEST_TEXT, UiText.Size.SMALL) + 16 : 0;
		int bpTabW = showTabs ? UiText.width(font, BACKPACKS_TEXT, UiText.Size.SMALL) + 16 : 0;
		int tabsW = ecTabW + bpTabW + 4;
		int headerInnerW = panelWidth - PANEL_PADDING * 2;
		boolean showTitle = true;
		int tabsX = panelX + PANEL_PADDING;
		int tabsY = panelY + (HEADER - TAB_HEIGHT) / 2;
		int headerTotalHeight = HEADER;

		int leftUsed = titleW;
		if (showTabs) {
			if (titleW + GAP + tabsW + GAP + toggleW + GAP + 90 <= headerInnerW) {
				tabsX = panelX + PANEL_PADDING + titleW + GAP;
				leftUsed = titleW + GAP + tabsW;
			} else if (tabsW + GAP + toggleW + GAP + 70 <= headerInnerW) {
				showTitle = false;
				tabsX = panelX + PANEL_PADDING;
				leftUsed = tabsW;
			} else {
				tabsX = panelX + PANEL_PADDING;
				tabsY = panelY + HEADER;
				headerTotalHeight = HEADER + SECOND_HEADER_HEIGHT;
			}
		}
		int maxRightW = Math.max(60, headerInnerW - leftUsed - GAP);
		int searchW = Math.min(SEARCH_WIDTH, Math.max(56, maxRightW - toggleW - GAP));
		int searchX = panelX + panelWidth - PANEL_PADDING - searchW;
		int searchY = panelY + (HEADER - SEARCH_HEIGHT) / 2;
		int toggleX = searchX - GAP - toggleW;
		int toggleY = panelY + (HEADER - TOGGLE_HEIGHT) / 2;

		// Build page boxes, honoring SplitMode (OFF, SECTIONS, or TABS).
		List<PageBox> boxes = new ArrayList<>();
		List<SectionHeader> sections = new ArrayList<>();
		int y = FADE / 2;
		int column = 0;
		int rowHeight = 0;
		boolean addedEnderChest = false;
		boolean addedBackpackSection = false;

		for (int page = 0; page < StorageScreens.PAGES; page++) {
			boolean exists = page == current || profile != null && profile.exists(page);
			if (!exists) {
				continue;
			}
			boolean isEnderChest = StorageScreens.isEnderChest(page);
			if (split == SplitMode.TABS && isEnderChest == backpacksTab) {
				continue;
			}
			if (split == SplitMode.SECTIONS) {
				if (isEnderChest && !addedEnderChest) {
					addedEnderChest = true;
					sections.add(new SectionHeader(ENDER_CHEST_TEXT, y, false));
					y += SECTION_HEADER;
				} else if (!isEnderChest && !addedBackpackSection) {
					addedBackpackSection = true;
					if (column > 0) {
						y += rowHeight + GAP;
						column = 0;
						rowHeight = 0;
					}
					if (addedEnderChest) {
						y += SECTION_DIVIDER_GAP;
					}
					sections.add(new SectionHeader(BACKPACKS_TEXT, y, addedEnderChest));
					y += SECTION_HEADER;
				}
			}

			StorageData.Page remembered = profile == null ? null : profile.page(page);
			int rows;
			boolean loaded;
			if (page == current) {
				rows = currentRows;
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
		int innerWidth = panelWidth - PANEL_PADDING * 2;
		int scrollX = panelX + PANEL_PADDING;
		int scrollY = panelY + headerTotalHeight;
		int scrollHeight = Math.max(SLOT * 2, panelHeight - headerTotalHeight - PANEL_PADDING / 2);
		int invGridX = invX + BOTTOM_PADDING;
		int invGridY = invY + BOTTOM_PADDING + LABEL;
		int invHotbarGap = hotbarGapForCell(invCellSize);
		float invItemScale = itemScaleForCell(invCellSize);

		SCROLL.setBounds(scrollX, scrollY, innerWidth, scrollHeight);
		SCROLL.setContentHeight(contentHeight);
		Layout next = new Layout(
			panelX, panelY, panelWidth, panelHeight,
			showTitle,
			showTabs, tabsX, tabsY, ecTabW, bpTabW,
			toggleX, toggleY, toggleW,
			searchX, searchY, searchW,
			navX, navY, navWidth, navHeight, navGridX, navCols, nav,
			invX, invY, invWidth, invHeight,
			invGridX, invGridY, invCellSize, invHotbarGap, invItemScale,
			new ScreenRectangle(scrollX, scrollY, innerWidth, scrollHeight),
			List.copyOf(sections),
			List.copyOf(boxes), contentHeight, current
		);
		layout = next;
		layoutScreenW = screen.width;
		layoutScreenH = screen.height;
		layoutColumns = chosenCols;
		layoutMode = mode;
		layoutSplit = split;
		layoutBackpacksTab = backpacksTab;
		layoutCurrent = current;
		layoutCurrentRows = currentRows;
		layoutProfile = profile;
		layoutProfileRevision = revision;
		layoutTextVersion = textVersion;

		// A newly opened page scrolls into view.
		if (pageChanged) {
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
		return next;
	}

	private static void placeSlots(ContainerScreen screen, Layout layout) {
		ChestMenu menu = menu(screen);
		snapshotOriginalSlots(menu);
		PageBox current = layout.box(layout.currentPage());
		int rows = StorageTracker.pageRows(menu);
		int scrollX = SCROLL.x();
		int scrollY = SCROLL.y();
		int scrollBottom = scrollY + SCROLL.height();
		int scrollOffset = SCROLL.offset();
		int invCell = layout.invCellSize();
		int invInset = (invCell - 16) / 2;
		int invGridX = layout.invGridX();
		int invGridY = layout.invGridY();
		int invHotbarY = invGridY + 3 * invCell + layout.invHotbarGap();
		int pageLeft = current == null ? 0 : scrollX + current.x() + PAGE_PADDING + 1;
		int pageTop = current == null ? 0 : scrollY + current.y() - scrollOffset + PAGE_PADDING + PAGE_TITLE + 1;

		for (Slot slot : menu.slots) {
			int x = HIDDEN;
			int y = HIDDEN;
			if (slot.container instanceof Inventory) {
				// Place slot.x/slot.y dead-centered inside each real cell so vanilla and EMUtils both hit the exact cell.
				int index = slot.getContainerSlot();
				if (index >= 0 && index < 9) {
					x = invGridX + index * invCell + invInset;
					y = invHotbarY + invInset;
				} else if (index >= 9 && index < 36) {
					x = invGridX + (index - 9) % GRID_COLUMNS * invCell + invInset;
					y = invGridY + (index - 9) / GRID_COLUMNS * invCell + invInset;
				}
			} else if (current != null && slot.index >= 9 && slot.index < 9 + rows * GRID_COLUMNS) {
				int cell = slot.index - 9;
				int candidateY = pageTop + cell / GRID_COLUMNS * SLOT;
				// Hide live slots scrolled completely outside the viewport so Minecraft skips extracting them.
				if (candidateY + 16 > scrollY && candidateY < scrollBottom) {
					x = pageLeft + cell % GRID_COLUMNS * SLOT;
					y = candidateY;
				}
			}
			slot.x = x;
			slot.y = y;
		}
	}

	// ---- scaled inventory slot helpers ----------------------------------------------------------

	/** Whether this slot belongs to a larger (>18px cell) player inventory panel. */
	public static boolean isScaledInventorySlot(Slot slot) {
		Layout current = layout;
		return current != null && current.invCellSize() > SLOT && slot.container instanceof Inventory && slot.x != HIDDEN;
	}

	/** Scales an individual inventory slot around its own center so the item fills its larger cell cleanly. */
	public static boolean pushInventoryTransform(GuiGraphicsExtractor context, Slot slot) {
		if (!isScaledInventorySlot(slot)) {
			return false;
		}
		Layout current = layout;
		if (current == null) {
			return false;
		}
		float scale = current.invItemScale();
		float cx = slot.x + 8.0F;
		float cy = slot.y + 8.0F;
		context.pose().pushMatrix();
		context.pose().translate(cx, cy);
		context.pose().scale(scale, scale);
		context.pose().translate(-cx, -cy);
		return true;
	}

	public static void popInventoryTransform(GuiGraphicsExtractor context) {
		context.pose().popMatrix();
	}

	/** Tests the exact full cell bounds centered around each scaled inventory slot (zero gaps or cross-slot drift). */
	public static boolean isHoveringScaledInventorySlot(Slot slot, double mouseX, double mouseY) {
		Layout current = layout;
		if (current == null) {
			return false;
		}
		double half = current.invCellSize() * 0.5;
		double cx = slot.x + 8.0;
		double cy = slot.y + 8.0;
		return mouseX >= cx - half && mouseX < cx + half && mouseY >= cy - half && mouseY < cy + half;
	}

	/** Whether this slot is hidden (navigation row, scrolled-out live slot, or inactive tab's live slot). */
	public static boolean isHiddenSlot(Slot slot) {
		return slot.x == HIDDEN;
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
			|| contains(mouseX, mouseY, layout.inventoryX(), layout.inventoryY(), layout.inventoryWidth(), layout.inventoryHeight())
			|| layout.nav() && contains(mouseX, mouseY, layout.navX(), layout.navY(), layout.navWidth(), layout.navHeight());
	}

	// ---- drawing --------------------------------------------------------------------------------

	// ----------
	// Layered storage overlay rendering
	// Description: Draws visible storage pages in stratum-separated passes (cards, baked slot grids, titles, highlights, cached static items, decorations, search dim) with strict row-level culling to avoid GuiRenderState's O(N^2) intersection scan and maximize GPU draw-call batching.
	// ----------
	/** Draws everything but the live slots, which the chest screen draws on top afterwards. */
	public static void render(ContainerScreen screen, GuiGraphicsExtractor context, int mouseX, int mouseY) {
		Minecraft client = Minecraft.getInstance();
		syncModelCache(client);
		suppressExternalSearch(screen);

		ANIM.frame();
		Layout layout = ensureLayout(screen);
		// Animate scroll before placing live slots so the open page never lags a frame behind while scrolling.
		SCROLL.animate(ANIM, "storage-scroll", mouseX, mouseY);
		placeSlots(screen, layout);

		Font font = client.font;
		UiTheme theme = UiTheme.current();
		UiOpacity.reset();
		StorageData.Profile profile = StorageData.current(client);
		ChestMenu menu = menu(screen);
		boolean liveLoaded = StorageTracker.loaded(menu);
		String query = normalizedQuery();
		boolean searching = !query.isEmpty();

		// Pass 0: main panel, header, optional split tabs, Normal view button, and search bar.
		UiShapes.shadow(context, layout.panelX(), layout.panelY(), layout.panelWidth(), layout.panelHeight(), 12, 14, theme.shadow());
		UiShapes.roundedRect(context, layout.panelX(), layout.panelY(), layout.panelWidth(), layout.panelHeight(), 12, theme.panel());
		if (layout.showTitle()) {
			UiText.drawCentered(context, font, TITLE_TEXT, UiText.Size.BOLD, layout.panelX() + PANEL_PADDING + 2, layout.panelY() + HEADER / 2, theme.text());
		}
		if (layout.showTabs()) {
			drawSplitTabs(context, font, theme, layout, profile, menu, liveLoaded, query, mouseX, mouseY);
		}
		drawViewToggle(context, font, theme, layout, mouseX, mouseY);
		drawSearch(context, font, theme, layout);

		boolean mouseInPages = inPages(mouseX, mouseY);
		int scrollX = SCROLL.x();
		int scrollY = SCROLL.y();
		int scrollBottom = scrollY + SCROLL.height();
		int scrollOffset = SCROLL.offset();

		// Collect visible pages and compute exact row-level visibility bounds + O(1) hovered item lookup.
		VISIBLE_PAGES.clear();
		ItemStack hovered = ItemStack.EMPTY;
		for (PageBox box : layout.pages()) {
			int x = scrollX + box.x();
			int y = scrollY + box.y() - scrollOffset;
			if (y + box.height() <= scrollY || y >= scrollBottom) {
				continue;
			}
			boolean current = box.page() == layout.currentPage();
			boolean hover = mouseInPages && !current && contains(mouseX, mouseY, x, y, box.width(), box.height());
			int gridX = x + PAGE_PADDING;
			int gridY = y + PAGE_PADDING + PAGE_TITLE;
			int firstRow = Math.max(0, Math.floorDiv(scrollY - gridY, SLOT));
			int lastRow = Math.min(box.rows() - 1, Math.floorDiv(scrollBottom - 1 - gridY, SLOT));
			StorageData.Page remembered = profile == null ? null : profile.page(box.page());
			PageCache cache = remembered == null ? null : pageCache(remembered);

			VisiblePage visible = acquireVisiblePage(VISIBLE_PAGES.size());
			visible.box = box;
			visible.x = x;
			visible.y = y;
			visible.gridX = gridX;
			visible.gridY = gridY;
			visible.firstRow = firstRow;
			visible.lastRow = lastRow;
			visible.current = current;
			visible.hover = hover;
			visible.remembered = remembered;
			visible.cache = cache;
			VISIBLE_PAGES.add(visible);

			if (hover && box.loaded() && remembered != null
				&& contains(mouseX, mouseY, gridX, gridY, GRID_WIDTH, box.rows() * SLOT)) {
				int cell = (mouseY - gridY) / SLOT * GRID_COLUMNS + (mouseX - gridX) / SLOT;
				ItemStack stack = remembered.item(cell);
				if (!stack.isEmpty()) {
					hovered = stack;
				}
			}
		}

		SCROLL.begin(context);
		if (layout.pages().isEmpty()) {
			context.nextStratum();
			UiText.drawCentered(context, font, EMPTY_TEXT, UiText.Size.BODY, scrollX + 4, scrollY + 20, theme.muted());
		} else {
			// Draw visible section headers & dividers when SplitMode.SECTIONS is enabled.
			if (!layout.sections().isEmpty()) {
				context.nextStratum();
				int lineRight = scrollX + SCROLL.contentWidth();
				for (SectionHeader section : layout.sections()) {
					int sy = scrollY + section.y() - scrollOffset;
					if (sy + SECTION_HEADER <= scrollY || sy - SECTION_DIVIDER_GAP >= scrollBottom) {
						continue;
					}
					if (section.divider()) {
						context.fill(scrollX, sy - SECTION_DIVIDER_GAP / 2, lineRight, sy - SECTION_DIVIDER_GAP / 2 + 1, theme.border());
					}
					UiText.drawCentered(context, font, section.label(), UiText.Size.LABEL, scrollX + 2, sy + SECTION_HEADER / 2 - 1, theme.textSecondary());
				}
			}
		}

		if (!VISIBLE_PAGES.isEmpty()) {
			int gridBorderColor = theme.segmentBackground();
			int gridInnerColor = UiTheme.mix(theme.segmentBackground(), theme.surfaceAlt(), 0.5F);
			Identifier gridTex = slotGridTexture(gridBorderColor, gridInnerColor);
			int opaqueWhite = UiOpacity.apply(0xFFFFFFFF);
			int surface = theme.surface();
			int surfaceHover = theme.surfaceHover();
			int accent = theme.accent();
			int openingBorder = UiTheme.fade(accent, 0.6F);
			int hoverBorder = theme.line();
			int normalBorder = theme.border();

			// Pass 1: page cards, each in its own small stratum so nine-slice blits never cross-scan other pages.
			for (int i = 0, n = VISIBLE_PAGES.size(); i < n; i++) {
				VisiblePage vp = VISIBLE_PAGES.get(i);
				context.nextStratum();
				int border = vp.current ? accent : vp.box.page() == openingPage ? openingBorder : vp.hover ? hoverBorder : normalBorder;
				UiShapes.borderedRect(context, vp.x, vp.y, vp.box.width(), vp.box.height(), 8, vp.hover ? surfaceHover : surface, border);
			}

			// Pass 2: baked slot grids (1 blit per loaded page, batched into 1 GPU draw call).
			context.nextStratum();
			for (int i = 0, n = VISIBLE_PAGES.size(); i < n; i++) {
				VisiblePage vp = VISIBLE_PAGES.get(i);
				if (vp.box.loaded() && vp.firstRow <= vp.lastRow) {
					drawSlotGridSlice(context, gridTex, vp.gridX, vp.gridY, vp.firstRow, vp.lastRow, opaqueWhite);
				}
			}

			// Pass 3: page titles and unloaded-page placeholders (skipped when scrolled outside viewport).
			context.nextStratum();
			for (int i = 0, n = VISIBLE_PAGES.size(); i < n; i++) {
				VisiblePage vp = VISIBLE_PAGES.get(i);
				int titleCenterY = vp.y + PAGE_PADDING + PAGE_TITLE / 2 - 1;
				if (titleCenterY + PAGE_TITLE > scrollY && titleCenterY - PAGE_TITLE < scrollBottom) {
					UiText.drawCentered(context, font, pageName(vp.box.page()), UiText.Size.LABEL, vp.x + PAGE_PADDING + 1, titleCenterY, vp.current ? theme.text() : theme.textSecondary());
				}
				if (!vp.box.loaded() && vp.gridY + SLOT > scrollY && vp.gridY < scrollBottom) {
					UiShapes.roundedRect(context, vp.gridX, vp.gridY, GRID_WIDTH, SLOT, 4, gridBorderColor);
					UiText.drawCentered(context, font, NOT_LOADED_TEXT, UiText.Size.SMALL, vp.gridX + 6, vp.gridY + SLOT / 2, theme.muted());
				}
			}

			// Pass 4a: search match highlights (drawn under rarity highlights and items).
			if (searching) {
				int matchColor = UiTheme.fade(accent, 0.55F);
				for (int i = 0, n = VISIBLE_PAGES.size(); i < n; i++) {
					VisiblePage vp = VISIBLE_PAGES.get(i);
					if (!vp.box.loaded() || vp.firstRow > vp.lastRow) {
						continue;
					}
					boolean useLive = vp.current && liveLoaded;
					if (useLive) {
						for (int row = vp.firstRow; row <= vp.lastRow; row++) {
							int cellY = vp.gridY + row * SLOT;
							boolean started = false;
							for (int col = 0; col < GRID_COLUMNS; col++) {
								ItemStack stack = menu.getSlot(9 + row * GRID_COLUMNS + col).getItem();
								if (!stack.isEmpty() && matches(stack, query)) {
									if (!started) {
										context.nextStratum();
										started = true;
									}
									int cellX = vp.gridX + col * SLOT;
									context.fill(cellX + 1, cellY + 1, cellX + SLOT - 1, cellY + SLOT - 1, matchColor);
								}
							}
						}
					} else if (vp.cache != null) {
						long matchMask = vp.cache.matchMask(query);
						if (matchMask == 0L) {
							continue;
						}
						for (int row = vp.firstRow; row <= vp.lastRow; row++) {
							int rowShift = row * GRID_COLUMNS;
							int rowBits = (int) ((matchMask >>> rowShift) & 0x1FFL);
							if (rowBits == 0) {
								continue;
							}
							context.nextStratum();
							int cellY = vp.gridY + row * SLOT;
							while (rowBits != 0) {
								int col = Integer.numberOfTrailingZeros(rowBits);
								rowBits &= rowBits - 1;
								int cellX = vp.gridX + col * SLOT;
								context.fill(cellX + 1, cellY + 1, cellX + SLOT - 1, cellY + SLOT - 1, matchColor);
							}
						}
					}
				}
			}

			// Pass 4b: rarity highlights for non-live pages (1 single-quad blit/fill per highlighted slot).
			if (RarityHighlight.enabled(RarityHighlight.Place.STORAGE)) {
				EMSkyblockConfig config = EMSkyblockClient.config();
				RarityHighlight.Style style = config.rarityStyle();
				float opacity = config.rarityOpacity() / 100.0F;
				for (int i = 0, n = VISIBLE_PAGES.size(); i < n; i++) {
					VisiblePage vp = VISIBLE_PAGES.get(i);
					if (!vp.box.loaded() || vp.firstRow > vp.lastRow || (vp.current && liveLoaded) || vp.cache == null || vp.cache.nonEmptyMask == 0L) {
						continue;
					}
					int[] rarityColors = vp.cache.rarityColors();
					long nonEmpty = vp.cache.nonEmptyMask;
					for (int row = vp.firstRow; row <= vp.lastRow; row++) {
						int rowShift = row * GRID_COLUMNS;
						int rowBits = (int) ((nonEmpty >>> rowShift) & 0x1FFL);
						if (rowBits == 0) {
							continue;
						}
						boolean started = false;
						int cellY = vp.gridY + row * SLOT + 1;
						while (rowBits != 0) {
							int col = Integer.numberOfTrailingZeros(rowBits);
							rowBits &= rowBits - 1;
							int color = rarityColors[rowShift + col];
							if (color != 0) {
								if (!started) {
									context.nextStratum();
									started = true;
								}
								RarityHighlight.drawStyle(context, color, vp.gridX + col * SLOT + 1, cellY, style, opacity);
							}
						}
					}
				}
			}

			// Pass 5: cached static item render states for non-live pages (batched into 1 atlas draw call).
			GuiRenderState renderState = ((GuiGraphicsAccessor) context).emskyblock$guiRenderState();
			Matrix3x2f itemPose = new Matrix3x2f(context.pose());
			ScreenRectangle scrollScissor = layout.scrollScissor();
			for (int i = 0, n = VISIBLE_PAGES.size(); i < n; i++) {
				VisiblePage vp = VISIBLE_PAGES.get(i);
				if (!vp.box.loaded() || vp.firstRow > vp.lastRow || (vp.current && liveLoaded) || vp.cache == null || vp.cache.nonEmptyMask == 0L) {
					continue;
				}
				long nonEmpty = vp.cache.nonEmptyMask;
				for (int row = vp.firstRow; row <= vp.lastRow; row++) {
					int rowShift = row * GRID_COLUMNS;
					int rowBits = (int) ((nonEmpty >>> rowShift) & 0x1FFL);
					if (rowBits == 0) {
						continue;
					}
					context.nextStratum();
					int cellY = vp.gridY + row * SLOT + 1;
					while (rowBits != 0) {
						int col = Integer.numberOfTrailingZeros(rowBits);
						rowBits &= rowBits - 1;
						StaticItemRenderState state = vp.cache.itemState(client, rowShift + col);
						if (state != null && !state.isEmpty()) {
							renderState.addItem(new GuiItemRenderState(itemPose, state, vp.gridX + col * SLOT + 1, cellY, scrollScissor));
						}
					}
				}
			}

			// Pass 6: item decorations only for slots with stack count > 1 or a durability bar.
			for (int i = 0, n = VISIBLE_PAGES.size(); i < n; i++) {
				VisiblePage vp = VISIBLE_PAGES.get(i);
				if (!vp.box.loaded() || vp.firstRow > vp.lastRow || (vp.current && liveLoaded) || vp.cache == null || vp.cache.decoratedMask == 0L) {
					continue;
				}
				long decorated = vp.cache.decoratedMask;
				for (int row = vp.firstRow; row <= vp.lastRow; row++) {
					int rowShift = row * GRID_COLUMNS;
					int rowBits = (int) ((decorated >>> rowShift) & 0x1FFL);
					if (rowBits == 0) {
						continue;
					}
					context.nextStratum();
					int cellY = vp.gridY + row * SLOT + 1;
					while (rowBits != 0) {
						int col = Integer.numberOfTrailingZeros(rowBits);
						rowBits &= rowBits - 1;
						context.itemDecorations(font, vp.remembered.item(rowShift + col), vp.gridX + col * SLOT + 1, cellY);
					}
				}
			}

			// Pass 7: search non-match dim overlay for non-live pages.
			if (searching) {
				for (int i = 0, n = VISIBLE_PAGES.size(); i < n; i++) {
					VisiblePage vp = VISIBLE_PAGES.get(i);
					if (!vp.box.loaded() || vp.firstRow > vp.lastRow || (vp.current && liveLoaded) || vp.cache == null) {
						continue;
					}
					long dimMask = vp.cache.nonEmptyMask & ~vp.cache.matchMask(query);
					if (dimMask == 0L) {
						continue;
					}
					for (int row = vp.firstRow; row <= vp.lastRow; row++) {
						int rowShift = row * GRID_COLUMNS;
						int rowBits = (int) ((dimMask >>> rowShift) & 0x1FFL);
						if (rowBits == 0) {
							continue;
						}
						context.nextStratum();
						int cellY = vp.gridY + row * SLOT;
						while (rowBits != 0) {
							int col = Integer.numberOfTrailingZeros(rowBits);
							rowBits &= rowBits - 1;
							int cellX = vp.gridX + col * SLOT;
							context.fill(cellX + 1, cellY + 1, cellX + SLOT - 1, cellY + SLOT - 1, DIM_OVERLAY_COLOR);
						}
					}
				}
			}
		}

		// Pass 8: scroll fades, scrollbar, inventory & quick-nav panels, then fresh stratum for vanilla live slots.
		context.nextStratum();
		SCROLL.end(context, theme.panel(), FADE, UiTheme.fade(theme.text(), 0.25F), UiTheme.fade(theme.text(), 0.45F));

		drawInventoryPanel(context, font, theme, layout);
		if (layout.nav()) {
			int navHover = drawNav(client, context, font, theme, layout, profile, mouseX, mouseY);
			if (navHover >= 0) {
				context.setTooltipForNextFrame(pageName(navHover), mouseX, mouseY);
			}
		}
		lastHoveredItem = hovered;
		if (!hovered.isEmpty() && menu.getCarried().isEmpty()) {
			context.setTooltipForNextFrame(font, hovered, mouseX, mouseY);
		}
		context.nextStratum();
	}

	/** The item currently hovered on a remembered (non-live) storage page, or empty. */
	public static ItemStack hoveredItem() {
		return lastHoveredItem;
	}

	/** Leftmost X pixel occupied by any panel of the storage overlay, or -1 if not laid out. */
	public static int leftEdge() {
		Layout current = layout;
		if (current == null) {
			return -1;
		}
		int left = Math.min(current.panelX(), current.inventoryX());
		if (current.nav()) {
			left = Math.min(left, current.navX());
		}
		return left;
	}

	/** Rightmost X pixel occupied by any panel of the storage overlay, or -1 if not laid out. */
	public static int rightEdge() {
		Layout current = layout;
		if (current == null) {
			return -1;
		}
		int right = Math.max(current.panelX() + current.panelWidth(), current.inventoryX() + current.inventoryWidth());
		if (current.nav()) {
			right = Math.max(right, current.navX() + current.navWidth());
		}
		return right;
	}

	/** The storage page index currently open in the overlay, or -1 when on the /storage overview. */
	public static int currentPage() {
		Layout current = layout;
		return current == null ? -1 : current.currentPage();
	}

	/** Dims the open page's items that don't match the search; drawn over the live slots. */
	public static void renderAfterSlots(ContainerScreen screen, GuiGraphicsExtractor context) {
		Layout layout = StorageOverlay.layout;
		String query = normalizedQuery();
		if (layout == null || query.isEmpty()) {
			return;
		}
		context.nextStratum();
		beginPageSlotClip(context);
		for (Slot slot : menu(screen).slots) {
			if (isPageSlot(slot) && !slot.getItem().isEmpty() && !matches(slot.getItem(), query)) {
				context.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, DIM_OVERLAY_COLOR);
			}
		}
		context.disableScissor();
	}

	private static void drawSplitTabs(
		GuiGraphicsExtractor context, Font font, UiTheme theme, Layout layout,
		StorageData.@Nullable Profile profile, ChestMenu menu, boolean liveLoaded, String query,
		int mouseX, int mouseY
	) {
		int x = layout.tabsX();
		int y = layout.tabsY();
		int ecW = layout.ecTabWidth();
		int bpW = layout.bpTabWidth();
		int totalW = ecW + bpW + 4;
		UiShapes.borderedRect(context, x, y, totalW, TAB_HEIGHT, 9, theme.segmentBackground(), theme.border());

		int ecX = x + 2;
		int bpX = ecX + ecW;
		boolean ecHover = contains(mouseX, mouseY, ecX, y + 2, ecW, TAB_HEIGHT - 4);
		boolean bpHover = contains(mouseX, mouseY, bpX, y + 2, bpW, TAB_HEIGHT - 4);
		int activeFill = UiTheme.fade(theme.accent(), 0.35F);

		if (!backpacksTab) {
			UiShapes.roundedRect(context, ecX, y + 2, ecW, TAB_HEIGHT - 4, 7, activeFill);
		} else if (ecHover) {
			UiShapes.roundedRect(context, ecX, y + 2, ecW, TAB_HEIGHT - 4, 7, theme.surfaceHover());
		}
		if (backpacksTab) {
			UiShapes.roundedRect(context, bpX, y + 2, bpW, TAB_HEIGHT - 4, 7, activeFill);
		} else if (bpHover) {
			UiShapes.roundedRect(context, bpX, y + 2, bpW, TAB_HEIGHT - 4, 7, theme.surfaceHover());
		}

		UiText.drawCentered(context, font, ENDER_CHEST_TEXT, UiText.Size.SMALL, ecX + 8, y + TAB_HEIGHT / 2, !backpacksTab ? theme.text() : theme.textSecondary());
		UiText.drawCentered(context, font, BACKPACKS_TEXT, UiText.Size.SMALL, bpX + 8, y + TAB_HEIGHT / 2, backpacksTab ? theme.text() : theme.textSecondary());

		// When searching, show a small accent dot on the inactive tab if it also contains matches.
		if (!query.isEmpty() && tabHasMatches(!backpacksTab, profile, layout.currentPage(), menu, liveLoaded, query)) {
			int dotX = backpacksTab ? ecX + ecW - 5 : bpX + bpW - 5;
			UiShapes.circle(context, dotX, y + TAB_HEIGHT / 2 - 2, 4, theme.accent());
		}
	}

	private static boolean tabHasMatches(boolean backpacks, StorageData.@Nullable Profile profile, int currentPage, ChestMenu menu, boolean liveLoaded, String query) {
		int from = backpacks ? StorageScreens.ENDER_CHEST_PAGES : 0;
		int to = backpacks ? StorageScreens.PAGES : StorageScreens.ENDER_CHEST_PAGES;
		for (int page = from; page < to; page++) {
			if (page == currentPage && liveLoaded) {
				int rows = StorageTracker.pageRows(menu);
				for (int i = 0; i < rows * GRID_COLUMNS; i++) {
					ItemStack stack = menu.getSlot(9 + i).getItem();
					if (!stack.isEmpty() && matches(stack, query)) {
						return true;
					}
				}
				continue;
			}
			StorageData.Page remembered = profile == null ? null : profile.page(page);
			if (remembered != null && pageCache(remembered).matchMask(query) != 0L) {
				return true;
			}
		}
		return false;
	}

	private static void drawViewToggle(GuiGraphicsExtractor context, Font font, UiTheme theme, Layout layout, int mouseX, int mouseY) {
		int x = layout.toggleX();
		int y = layout.toggleY();
		int width = layout.toggleWidth();
		boolean hover = contains(mouseX, mouseY, x, y, width, TOGGLE_HEIGHT);
		UiShapes.borderedRect(context, x, y, width, TOGGLE_HEIGHT, 9, hover ? theme.surfaceHover() : theme.surface(), hover ? theme.line() : theme.border());
		UiText.drawCentered(context, font, NORMAL_VIEW_TEXT, UiText.Size.SMALL, x + 7, y + TOGGLE_HEIGHT / 2, hover ? theme.text() : theme.textSecondary());
	}

	private static void drawSearch(GuiGraphicsExtractor context, Font font, UiTheme theme, Layout layout) {
		int x = layout.searchX();
		int y = layout.searchY();
		int width = layout.searchWidth();
		UiShapes.borderedRect(context, x, y, width, SEARCH_HEIGHT, 9, theme.surface(), SEARCH.focused() ? theme.accent() : theme.border());
		UiIcons.draw(context, HubIcons.SEARCH, x + 7, y + SEARCH_HEIGHT / 2 - 4, 9, theme.textSecondary());
		SEARCH.draw(context, font, theme, x + 20, y + SEARCH_HEIGHT / 2, width - 26, SEARCH_PLACEHOLDER);
	}

	private static void drawInventoryPanel(GuiGraphicsExtractor context, Font font, UiTheme theme, Layout layout) {
		int x = layout.inventoryX();
		int y = layout.inventoryY();
		int width = layout.inventoryWidth();
		int height = layout.inventoryHeight();
		context.nextStratum();
		UiShapes.shadow(context, x, y, width, height, 10, 12, theme.shadow());
		UiShapes.roundedRect(context, x, y, width, height, 10, theme.panel());
		UiText.drawCentered(context, font, INVENTORY_TEXT, UiText.Size.LABEL, x + BOTTOM_PADDING + 1, y + BOTTOM_PADDING + LABEL / 2 - 1, theme.textSecondary());
		int gridBorderColor = theme.segmentBackground();
		int gridInnerColor = UiTheme.mix(theme.segmentBackground(), theme.surfaceAlt(), 0.5F);
		int cell = layout.invCellSize();
		int gridW = GRID_COLUMNS * cell;
		int gridX = layout.invGridX();
		int gridY = layout.invGridY();
		int tint = UiOpacity.apply(0xFFFFFFFF);
		context.nextStratum();
		if (cell == SLOT) {
			Identifier gridTex = slotGridTexture(gridBorderColor, gridInnerColor);
			context.blit(RenderPipelines.GUI_TEXTURED, gridTex, gridX, gridY, 0.0F, 0.0F, GRID_WIDTH, SLOT * 3, GRID_WIDTH, SLOT * 3, GRID_WIDTH, GRID_TEXTURE_HEIGHT, tint);
			context.blit(RenderPipelines.GUI_TEXTURED, gridTex, gridX, gridY + SLOT * 3 + layout.invHotbarGap(), 0.0F, 0.0F, GRID_WIDTH, SLOT, GRID_WIDTH, SLOT, GRID_WIDTH, GRID_TEXTURE_HEIGHT, tint);
		} else {
			Identifier invTex = invGridTexture(cell, gridBorderColor, gridInnerColor);
			int texH = cell * 3;
			context.blit(RenderPipelines.GUI_TEXTURED, invTex, gridX, gridY, 0.0F, 0.0F, gridW, texH, gridW, texH, gridW, texH, tint);
			context.blit(RenderPipelines.GUI_TEXTURED, invTex, gridX, gridY + texH + layout.invHotbarGap(), 0.0F, 0.0F, gridW, cell, gridW, cell, gridW, texH, tint);
		}
	}

	/** The quick-jump page buttons (rail or horizontal grid depending on layout mode). Returns the hovered page, or -1. */
	private static int drawNav(Minecraft client, GuiGraphicsExtractor context, Font font, UiTheme theme, Layout layout, StorageData.@Nullable Profile profile, int mouseX, int mouseY) {
		int x = layout.navX();
		int y = layout.navY();
		int width = layout.navWidth();
		int height = layout.navHeight();
		boolean rail = layout.navCols() == RAIL_COLUMNS;
		int padding = rail ? RAIL_PADDING : BOTTOM_PADDING;
		UiText.Size labelSize = rail ? UiText.Size.SMALL : UiText.Size.LABEL;

		context.nextStratum();
		UiShapes.shadow(context, x, y, width, height, 10, 12, theme.shadow());
		UiShapes.roundedRect(context, x, y, width, height, 10, theme.panel());
		int hovered = -1;
		int labelX = layout.navGridX() + 1;
		UiText.drawCentered(context, font, ENDER_CHEST_TEXT, labelSize, labelX, y + padding + LABEL / 2 - 1, theme.textSecondary());
		UiText.drawCentered(context, font, BACKPACKS_TEXT, labelSize, labelX, navBackpackLabelY(layout) + LABEL / 2 - 1, theme.textSecondary());

		float roundness = UiStyle.roundness();
		int navRadius = roundness >= 1.0F ? 4 : Math.round(4 * roundness);
		Identifier cellTex = navRadius > 0 ? navCellTexture(navRadius) : null;
		int currentBg = UiTheme.fade(theme.accent(), 0.45F);
		int hoverBg = theme.surfaceHover();
		int normalBg = theme.segmentBackground();
		int missingBg = UiTheme.fade(normalBg, 0.4F);

		// Draw all 27 nav cell backgrounds in one batched stratum (1 quad each instead of 9 nine-slice quads).
		context.nextStratum();
		for (int page = 0; page < StorageScreens.PAGES; page++) {
			int cellX = navCellX(layout, page);
			int cellY = navCellY(layout, page);
			boolean exists = page == layout.currentPage() || profile != null && profile.exists(page);
			boolean current = page == layout.currentPage();
			boolean hover = exists && contains(mouseX, mouseY, cellX, cellY, SLOT, SLOT);
			int color = UiOpacity.apply(exists ? (current ? currentBg : hover ? hoverBg : normalBg) : missingBg);
			if (cellTex == null) {
				context.fill(cellX, cellY, cellX + SLOT, cellY + SLOT, color);
			} else {
				context.blit(RenderPipelines.GUI_TEXTURED, cellTex, cellX, cellY, 0.0F, 0.0F, SLOT, SLOT, navCellTexSize, navCellTexSize, navCellTexSize, navCellTexSize, color);
			}
			if (hover) {
				hovered = page;
			}
		}

		// Draw existing page icons in a separate stratum using cached static render states.
		context.nextStratum();
		GuiRenderState renderState = ((GuiGraphicsAccessor) context).emskyblock$guiRenderState();
		Matrix3x2f itemPose = new Matrix3x2f(context.pose());
		for (int page = 0; page < StorageScreens.PAGES; page++) {
			boolean exists = page == layout.currentPage() || profile != null && profile.exists(page);
			if (!exists) {
				continue;
			}
			ItemStack icon = profile == null ? ItemStack.EMPTY : profile.icon(page);
			if (icon.isEmpty()) {
				icon = defaultNavIcon(page);
			}
			StaticItemRenderState state = navIconState(client, icon);
			if (!state.isEmpty()) {
				renderState.addItem(new GuiItemRenderState(itemPose, state, navCellX(layout, page) + 1, navCellY(layout, page) + 1, null));
			}
		}
		return hovered;
	}

	private static void drawSlotGridSlice(GuiGraphicsExtractor context, Identifier texture, int x, int gridY, int firstRow, int lastRow, int tint) {
		for (int row = firstRow; row <= lastRow; ) {
			int chunk = Math.min(GRID_MAX_ROWS, lastRow - row + 1);
			int sliceHeight = chunk * SLOT;
			context.blit(
				RenderPipelines.GUI_TEXTURED, texture,
				x, gridY + row * SLOT,
				0.0F, 0.0F,
				GRID_WIDTH, sliceHeight,
				GRID_WIDTH, sliceHeight,
				GRID_WIDTH, GRID_TEXTURE_HEIGHT,
				tint
			);
			row += chunk;
		}
	}

	private static Identifier slotGridTexture(int borderColor, int innerColor) {
		if (slotGridTexture != null && slotGridBorderKey == borderColor && slotGridInnerKey == innerColor) {
			return slotGridTexture;
		}
		Minecraft client = Minecraft.getInstance();
		if (slotGridTexture != null) {
			client.getTextureManager().release(slotGridTexture);
		}
		slotGridBorderKey = borderColor;
		slotGridInnerKey = innerColor;
		slotGridTexture = Identifier.fromNamespaceAndPath(EMSkyblockClient.MOD_ID, "storage/slot_grid_" + textureGeneration++);
		client.getTextureManager().register(slotGridTexture, new DynamicTexture(() -> "EMSkyblock storage slot grid", bakeGridImage(SLOT, GRID_MAX_ROWS, borderColor, innerColor)));
		return slotGridTexture;
	}

	private static Identifier invGridTexture(int cellSize, int borderColor, int innerColor) {
		if (invGridTexture != null && invGridCellKey == cellSize && invGridBorderKey == borderColor && invGridInnerKey == innerColor) {
			return invGridTexture;
		}
		Minecraft client = Minecraft.getInstance();
		if (invGridTexture != null) {
			client.getTextureManager().release(invGridTexture);
		}
		invGridCellKey = cellSize;
		invGridBorderKey = borderColor;
		invGridInnerKey = innerColor;
		invGridTexture = Identifier.fromNamespaceAndPath(EMSkyblockClient.MOD_ID, "storage/inv_grid_" + textureGeneration++);
		client.getTextureManager().register(invGridTexture, new DynamicTexture(() -> "EMSkyblock storage inventory grid", bakeGridImage(cellSize, 3, borderColor, innerColor)));
		return invGridTexture;
	}

	private static NativeImage bakeGridImage(int cellSize, int rows, int borderColor, int innerColor) {
		int width = GRID_COLUMNS * cellSize;
		int height = rows * cellSize;
		NativeImage image = new NativeImage(width, height, false);
		for (int py = 0; py < height; py++) {
			int ly = py % cellSize;
			boolean borderY = ly == 0 || ly == cellSize - 1;
			for (int px = 0; px < width; px++) {
				int lx = px % cellSize;
				boolean border = borderY || lx == 0 || lx == cellSize - 1;
				image.setPixel(px, py, border ? borderColor : innerColor);
			}
		}
		return image;
	}

	private static Identifier navCellTexture(int radius) {
		int scale = Math.max(1, (int) Math.ceil(Minecraft.getInstance().getWindow().getGuiScale()));
		if (navCellTexture != null && navCellRadiusKey == radius && navCellScaleKey == scale) {
			return navCellTexture;
		}
		Minecraft client = Minecraft.getInstance();
		if (navCellTexture != null) {
			client.getTextureManager().release(navCellTexture);
		}
		int size = SLOT * scale;
		float half = size * 0.5F;
		float shapeRadius = Math.min(radius, SLOT / 2) * scale;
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
		navCellRadiusKey = radius;
		navCellScaleKey = scale;
		navCellTexSize = size;
		navCellTexture = Identifier.fromNamespaceAndPath(EMSkyblockClient.MOD_ID, "storage/nav_cell_" + textureGeneration++);
		client.getTextureManager().register(navCellTexture, VersionedTextures.smoothTexture(() -> "EMSkyblock storage nav cell", image));
		return navCellTexture;
	}

	private static void syncModelCache(Minecraft client) {
		ItemModel sentinel = client.getModelManager().getItemModel(STONE_MODEL);
		if (sentinel != cachedModelSentinel || client.level != cachedLevel) {
			cachedModelSentinel = sentinel;
			cachedLevel = client.level;
			PAGE_CACHES.clear();
			NAV_ICON_STATES.clear();
		}
	}

	private static PageCache pageCache(StorageData.Page page) {
		PageCache cache = PAGE_CACHES.get(page);
		if (cache == null) {
			cache = new PageCache(page);
			PAGE_CACHES.put(page, cache);
		}
		return cache;
	}

	private static StaticItemRenderState resolveStaticState(Minecraft client, ItemStack stack) {
		StaticItemRenderState state = new StaticItemRenderState();
		client.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.GUI, client.level, client.player, 0);
		return state;
	}

	private static ItemStack defaultNavIcon(int page) {
		if (StorageScreens.isEnderChest(page)) {
			if (enderChestIcon == null) {
				enderChestIcon = new ItemStack(Items.ENDER_CHEST);
			}
			return enderChestIcon;
		}
		if (chestIcon == null) {
			chestIcon = new ItemStack(Items.CHEST);
		}
		return chestIcon;
	}

	private static StaticItemRenderState navIconState(Minecraft client, ItemStack stack) {
		CachedIcon cached = NAV_ICON_STATES.get(stack);
		if (cached != null) {
			if (!cached.skinPending) {
				return cached.state;
			}
			ResolvableProfile profile = stack.get(DataComponents.PROFILE);
			if (profile != null && !client.playerSkinRenderCache().lookup(profile).isDone()) {
				return cached.state;
			}
			cached.state = resolveStaticState(client, stack);
			cached.skinPending = false;
			return cached.state;
		}
		if (NAV_ICON_STATES.size() > 128) {
			NAV_ICON_STATES.clear();
		}
		ResolvableProfile profile = stack.get(DataComponents.PROFILE);
		boolean pending = profile != null && !client.playerSkinRenderCache().lookup(profile).isDone();
		StaticItemRenderState resolved = resolveStaticState(client, stack);
		NAV_ICON_STATES.put(stack, new CachedIcon(resolved, pending));
		return resolved;
	}

	private static final VisiblePage[] VISIBLE_POOL = createVisiblePool();

	private static VisiblePage[] createVisiblePool() {
		VisiblePage[] pool = new VisiblePage[StorageScreens.PAGES];
		for (int i = 0; i < pool.length; i++) {
			pool[i] = new VisiblePage();
		}
		return pool;
	}

	private static VisiblePage acquireVisiblePage(int index) {
		return index < VISIBLE_POOL.length ? VISIBLE_POOL[index] : new VisiblePage();
	}

	private static int navBackpackLabelY(Layout layout) {
		if (layout.navCols() == RAIL_COLUMNS) {
			return layout.navY() + RAIL_PADDING + LABEL + SLOT * 3 + RAIL_SECTION_GAP;
		}
		return layout.navY() + BOTTOM_PADDING + LABEL + SLOT + 4;
	}

	private static int navCellX(Layout layout, int page) {
		int cols = layout.navCols();
		int column = StorageScreens.isEnderChest(page) ? page % cols : (page - StorageScreens.ENDER_CHEST_PAGES) % cols;
		return layout.navGridX() + column * SLOT;
	}

	private static int navCellY(Layout layout, int page) {
		int cols = layout.navCols();
		if (StorageScreens.isEnderChest(page)) {
			int padding = cols == RAIL_COLUMNS ? RAIL_PADDING : BOTTOM_PADDING;
			int row = page / cols;
			return layout.navY() + padding + LABEL + row * SLOT;
		}
		int row = (page - StorageScreens.ENDER_CHEST_PAGES) / cols;
		return navBackpackLabelY(layout) + LABEL + row * SLOT;
	}

	private static Component pageName(int page) {
		return PAGE_NAMES[page];
	}

	private static String normalizedQuery() {
		String raw = SEARCH.text();
		if (raw.equals(lastRawQuery)) {
			return cachedNormalizedQuery;
		}
		lastRawQuery = raw;
		cachedNormalizedQuery = raw.strip().toLowerCase(Locale.ROOT);
		return cachedNormalizedQuery;
	}

	private static String searchText(ItemStack stack) {
		if (SEARCH_TEXT.size() > 4096) {
			SEARCH_TEXT.clear();
		}
		return SEARCH_TEXT.computeIfAbsent(stack, item -> {
			StringBuilder builder = new StringBuilder(item.getHoverName().getString());
			for (Component line : item.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
				builder.append('\n').append(line.getString());
			}
			String plain = ChatFormatting.stripFormatting(builder.toString());
			return plain == null ? "" : plain.toLowerCase(Locale.ROOT);
		});
	}

	/** Whether the item's name or lore contains the search, ignoring case and formatting. */
	static boolean matches(ItemStack stack, String query) {
		if (stack.isEmpty()) {
			return false;
		}
		return searchText(stack).contains(query);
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
		boolean onSearch = contains(mouseX, mouseY, layout.searchX(), layout.searchY(), layout.searchWidth(), SEARCH_HEIGHT);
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
		if (layout.showTabs()) {
			int ecX = layout.tabsX() + 2;
			int bpX = ecX + layout.ecTabWidth();
			if (contains(mouseX, mouseY, ecX, layout.tabsY(), layout.ecTabWidth(), TAB_HEIGHT)) {
				if (backpacksTab) {
					backpacksTab = false;
					SCROLL.jumpTo(0);
					StorageOverlay.layout = null;
					layout(screen);
				}
				return true;
			}
			if (contains(mouseX, mouseY, bpX, layout.tabsY(), layout.bpTabWidth(), TAB_HEIGHT)) {
				if (!backpacksTab) {
					backpacksTab = true;
					SCROLL.jumpTo(0);
					StorageOverlay.layout = null;
					layout(screen);
				}
				return true;
			}
		}
		if (contains(mouseX, mouseY, layout.toggleX(), layout.toggleY(), layout.toggleWidth(), TOGGLE_HEIGHT)) {
			switchToNormalView(screen);
			return true;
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
		if (layout.nav() && contains(mouseX, mouseY, layout.navX(), layout.navY(), layout.navWidth(), layout.navHeight())) {
			StorageData.Profile profile = StorageData.current(Minecraft.getInstance());
			for (int page = 0; page < StorageScreens.PAGES; page++) {
				boolean exists = profile != null && profile.exists(page);
				if (exists && contains(mouseX, mouseY, navCellX(layout, page), navCellY(layout, page), SLOT, SLOT)) {
					if (layout.showTabs()) {
						boolean targetBackpacks = !StorageScreens.isEnderChest(page);
						if (backpacksTab != targetBackpacks) {
							backpacksTab = targetBackpacks;
							SCROLL.jumpTo(0);
							StorageOverlay.layout = null;
							layout(screen);
						}
					}
					if (page != layout.currentPage()) {
						open(page);
					}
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
			SEARCH.keyPressed(input, () -> {
			});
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
		suppressedSearchScreen = null;
		suppressedWidgetsSize = -1;
		lastHoveredItem = ItemStack.EMPTY;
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
		lastRawQuery = "";
		cachedNormalizedQuery = "";
	}

	static void resetForChecks() {
		SCROLL.reset();
		normalViewOverride = false;
		backpacksTab = false;
		suppressedSearchScreen = null;
		suppressedWidgetsSize = -1;
		layout = null;
		layoutScreenW = -1;
		layoutScreenH = -1;
		layoutColumns = -1;
		layoutMode = null;
		layoutSplit = null;
		layoutBackpacksTab = false;
		layoutCurrent = Integer.MIN_VALUE;
		layoutCurrentRows = -1;
		layoutProfile = null;
		layoutProfileRevision = -1;
		layoutTextVersion = -1;
		PAGE_CACHES.clear();
		NAV_ICON_STATES.clear();
		SEARCH_TEXT.clear();
		lastCurrentPage = -1;
		lastOpenMillis = 0;
		openingPage = -1;
		setSearchForChecks("");
	}
}
