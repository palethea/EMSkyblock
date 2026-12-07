package net.emskyblock.client.skyblock.storage;

import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.debug.DevChecks;
import net.emskyblock.client.versioned.VersionedScreens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static net.emskyblock.client.debug.DevChecks.check;
import static net.emskyblock.client.debug.DevChecks.checkEquals;

/**
 * Dev checks for the storage overlay. Hypixel's storage screens are imitated with chest screens of the same
 * titles and layout, opened on the client and filled with items, so the tracker, the overlay's layout, search and
 * saving are checked against real chest screens.
 */
public final class StorageChecks {
	private StorageChecks() {
	}

	public static void register() {
		if (!DevChecks.active()) {
			return;
		}
		DevChecks.add(new DevChecks.Step("storage titles", 0, client -> {
		}, client -> {
			checkEquals(StorageScreens.Kind.OVERVIEW, StorageScreens.kind("Storage"), "the overview");
			checkEquals(2, StorageScreens.kind("Ender Chest (3/9)").page(), "ender chest page 3 is page 2");
			checkEquals(2, StorageScreens.kind("Ender Chest ✦ (3/9)").page(), "ender chest page with the star");
			checkEquals(10, StorageScreens.kind("Jumbo Backpack (Slot #2)").page(), "backpack slot 2 is page 10");
			checkEquals(26, StorageScreens.kind("Greater Backpack ✦ (Slot #18)").page(), "backpack slot 18 is the last page");
			check(!StorageScreens.kind("Ender Chest").storage(), "a plain ender chest isn't storage");
			checkEquals("enderchest 3", StorageScreens.command(2), "the command for ender chest page 3");
			checkEquals("backpack 2", StorageScreens.command(10), "the command for backpack slot 2");
			StorageData.clearForChecks();
			StorageOverlay.resetForChecks();
		}));

		DevChecks.add(new DevChecks.Step("the overview", 10, client -> {
			SimpleContainer items = new SimpleContainer(54);
			fill(items, 0, 9, Items.STAINED_GLASS_PANE.black());
			for (int page = 0; page < 9; page++) {
				items.setItem(9 + page, new ItemStack(page < 3 ? Items.ENDER_CHEST : page < 5 ? Items.DYE.gray() : Items.STAINED_GLASS_PANE.red()));
			}
			for (int slot = 0; slot < 18; slot++) {
				items.setItem(27 + slot, new ItemStack(slot == 0 || slot == 2 ? Items.PLAYER_HEAD : Items.STAINED_GLASS_PANE.brown()));
			}
			open(client, ChestMenu.sixRows(1, client.player.getInventory(), items), "Storage");
		}, client -> {
			StorageData.Profile profile = StorageData.current(client);
			check(StorageOverlay.active(VersionedScreens.screen(client)), "the overlay replaces the overview");
			check(profile != null && profile.exists(0) && profile.exists(2), "ender chest pages 1 and 3 exist");
			check(profile != null && !profile.exists(3) && !profile.exists(5), "locked ender chest pages don't");
			check(profile != null && profile.exists(9) && profile.exists(11) && !profile.exists(10), "backpack slots 1 and 3 exist, 2 doesn't");
			check(profile != null && profile.icon(9).is(Items.PLAYER_HEAD), "a backpack's icon is remembered");
			DevChecks.screenshot(client, "storage-overview");
		}));

		DevChecks.add(new DevChecks.Step("an ender chest page", 10, client -> {
			SimpleContainer items = new SimpleContainer(54);
			fill(items, 0, 9, Items.STAINED_GLASS_PANE.black());
			items.setItem(9, new ItemStack(Items.DIAMOND, 32));
			items.setItem(10, named(Items.IRON_SWORD, "Aspect of the End"));
			items.setItem(20, new ItemStack(Items.GOLD_INGOT, 64));
			items.setItem(53, new ItemStack(Items.EMERALD, 5));
			open(client, ChestMenu.sixRows(2, client.player.getInventory(), items), "Ender Chest (1/9)");
		}, client -> {
			StorageData.Profile profile = StorageData.current(client);
			StorageData.Page page = profile == null ? null : profile.page(0);
			check(page != null, "the page is remembered");
			if (page != null) {
				checkEquals(5, page.rows(), "an ender chest page has five rows");
				check(page.item(0).is(Items.DIAMOND) && page.item(0).getCount() == 32, "its first item");
				check(page.item(44).is(Items.EMERALD), "its last item");
			}
			if (VersionedScreens.screen(client) instanceof ContainerScreen screen) {
				int[] box = StorageOverlay.pageBoxOnScreen(0);
				Slot first = screen.getMenu().getSlot(9);
				check(box != null && first.x > box[0] && first.x < box[0] + box[2] && first.y > box[1] && first.y < box[1] + box[3], "the page's slots are inside its box (" + first.x + ", " + first.y + ")");
				check(screen.getMenu().getSlot(0).x < -1000, "the navigation row is hidden");
				Slot hotbar = screen.getMenu().slots.get(screen.getMenu().slots.size() - 9);
				check(hotbar.x > 0 && hotbar.y > first.y, "the hotbar is in the inventory panel, below the pages");
			}
			DevChecks.screenshot(client, "storage-ender-chest-page");
		}));

		DevChecks.add(new DevChecks.Step("a backpack next to the remembered page", 10, client -> {
			SimpleContainer items = new SimpleContainer(45);
			fill(items, 0, 9, Items.STAINED_GLASS_PANE.black());
			items.setItem(9, new ItemStack(Items.ENCHANTED_BOOK));
			items.setItem(12, new ItemStack(Items.BLAZE_ROD, 16));
			open(client, new ChestMenu(net.minecraft.world.inventory.MenuType.GENERIC_9x5, 3, client.player.getInventory(), items, 5), "Jumbo Backpack (Slot #1)");
		}, client -> {
			StorageData.Profile profile = StorageData.current(client);
			StorageData.Page page = profile == null ? null : profile.page(9);
			check(page != null && page.rows() == 4, "the backpack is remembered with four rows");
			check(profile != null && profile.page(0) != null && profile.page(0).item(0).is(Items.DIAMOND), "the ender chest page is still remembered");
			check(StorageOverlay.pageBoxOnScreen(0) != null, "the ender chest page is drawn next to it");
			DevChecks.screenshot(client, "storage-backpack");
		}));

		DevChecks.add(new DevChecks.Step("search", 5, client -> StorageOverlay.setSearchForChecks("aspect"), client -> {
			check(StorageOverlay.matches(named(Items.IRON_SWORD, "Aspect of the End"), "aspect"), "the search matches an item's name");
			check(!StorageOverlay.matches(new ItemStack(Items.DIAMOND), "aspect"), "and not other items");
			DevChecks.screenshot(client, "storage-search");
			StorageOverlay.setSearchForChecks("");
		}));

		DevChecks.add(new DevChecks.Step("clicking another page opens it", 5, client -> StorageOverlay.scrollToTopForChecks(), client -> {
			int[] box = StorageOverlay.pageBoxOnScreen(0);
			if (box != null && VersionedScreens.screen(client) instanceof ContainerScreen screen) {
				MouseButtonEvent click = new MouseButtonEvent(box[0] + box[2] / 2.0, box[1] + 4.0, new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0));
				check(StorageOverlay.mouseClicked(screen, click), "a click on another page is the overlay's");
			} else {
				check(false, "the ender chest page's box to click");
			}
		}));

		DevChecks.add(new DevChecks.Step("remembered after a restart", 0, client -> {
		}, client -> {
			client.gui.setScreen(null);
			StorageData.flush(client);
			StorageData.clearForChecks();
			StorageData.Profile profile = StorageData.current(client);
			StorageData.Page page = profile == null ? null : profile.page(0);
			check(page != null && page.item(1).getHoverName().getString().equals("Aspect of the End"), "pages are read back from disk with their items");
			check(profile != null && profile.exists(11) && !profile.exists(10), "and which pages exist");
		}));

		DevChecks.add(new DevChecks.Step("turned off, it's a normal chest", 5, client -> {
			EMSkyblockClient.config().setStorageOverlay(false);
			SimpleContainer items = new SimpleContainer(54);
			fill(items, 0, 9, Items.STAINED_GLASS_PANE.black());
			open(client, ChestMenu.sixRows(4, client.player.getInventory(), items), "Ender Chest (2/9)");
		}, client -> {
			check(!StorageOverlay.active(VersionedScreens.screen(client)), "the overlay stays out of the way");
			DevChecks.screenshot(client, "storage-off");
			EMSkyblockClient.config().setStorageOverlay(true);
			client.gui.setScreen(null);
		}));
	}

	private static void open(Minecraft client, ChestMenu menu, String title) {
		client.gui.setScreen(new ContainerScreen(menu, client.player.getInventory(), Component.literal(title)));
	}

	private static void fill(SimpleContainer items, int from, int to, net.minecraft.world.item.Item item) {
		for (int slot = from; slot < to; slot++) {
			items.setItem(slot, new ItemStack(item));
		}
	}

	private static ItemStack named(net.minecraft.world.item.Item item, String name) {
		ItemStack stack = new ItemStack(item);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
		return stack;
	}
}
