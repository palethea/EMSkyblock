package net.emskyblock.client.skyblock.storage;

import java.util.ArrayList;
import java.util.List;
import net.emskyblock.client.skyblock.SkyblockLocation;
import net.emskyblock.client.versioned.VersionedScreens;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * Remembers storage pages while they're open: every tick a storage page or the overview is open, its items are
 * copied into {@link StorageData}. Nothing is copied until Hypixel has filled the screen, so a page that's still
 * loading never replaces what was remembered with an empty one.
 */
public final class StorageTracker {
	/** In the overview: a locked ender chest page, or a backpack slot with no backpack. */
	private static final List<Item> EMPTY_PAGE_ITEMS = List.of(Items.STAINED_GLASS_PANE.red(), Items.STAINED_GLASS_PANE.brown(), Items.DYE.gray());

	private StorageTracker() {
	}

	public static void register() {
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> StorageData.flush(client)));
		ClientLifecycleEvents.CLIENT_STOPPING.register(StorageData::flush);
	}

	/** The storage screen open now, or null. */
	public static @Nullable ContainerScreen storageScreen(Minecraft client) {
		if (SkyblockLocation.onSkyblock() && VersionedScreens.screen(client) instanceof ContainerScreen screen && kind(screen).storage()) {
			return screen;
		}
		return null;
	}

	public static StorageScreens.Kind kind(ContainerScreen screen) {
		return StorageScreens.kind(ChatFormatting.stripFormatting(screen.getTitle().getString()));
	}

	/** Call every client tick. */
	public static void tick(Minecraft client) {
		ContainerScreen screen = storageScreen(client);
		if (screen == null) {
			StorageData.flush(client);
			return;
		}
		StorageData.Profile profile = StorageData.current(client);
		if (profile == null) {
			return;
		}
		StorageScreens.Kind kind = kind(screen);
		ChestMenu menu = screen.getMenu();
		if (kind.overview()) {
			rememberOverview(menu, profile);
		} else if (loaded(menu)) {
			rememberPage(menu, kind.page(), profile);
		}
	}

	/** Whether Hypixel has filled the page: its navigation row has arrived. */
	public static boolean loaded(ChestMenu menu) {
		for (int i = 0; i < 9 && i < menu.slots.size(); i++) {
			if (!menu.getSlot(i).getItem().isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/** How many rows of items a page has: the chest's rows without the navigation row. */
	public static int pageRows(ChestMenu menu) {
		return Math.max(1, menu.getRowCount() - 1);
	}

	private static void rememberPage(ChestMenu menu, int index, StorageData.Profile profile) {
		int rows = pageRows(menu);
		StorageData.Page old = profile.page(index);
		boolean changed = old == null || old.rows() != rows;
		List<ItemStack> items = new ArrayList<>(rows * 9);
		for (int i = 0; i < rows * 9; i++) {
			ItemStack stack = menu.getSlot(9 + i).getItem();
			items.add(stack.copy());
			if (!changed && !ItemStack.matches(old.item(i), stack)) {
				changed = true;
			}
		}
		if (changed) {
			profile.setPage(index, new StorageData.Page(rows, items));
		}
	}

	private static void rememberOverview(ChestMenu menu, StorageData.Profile profile) {
		for (int page = 0; page < StorageScreens.PAGES; page++) {
			int slot = StorageScreens.overviewSlot(page);
			if (slot >= menu.slots.size()) {
				continue;
			}
			ItemStack stack = menu.getSlot(slot).getItem();
			// Not arrived yet.
			if (stack.isEmpty()) {
				continue;
			}
			boolean exists = !EMPTY_PAGE_ITEMS.contains(stack.getItem());
			if (profile.exists(page) != exists || exists && !ItemStack.matches(profile.icon(page), stack)) {
				profile.setPresent(page, exists, stack.copy());
			}
		}
	}
}
