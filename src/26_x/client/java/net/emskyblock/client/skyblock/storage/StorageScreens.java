package net.emskyblock.client.skyblock.storage;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Hypixel's storage screens, recognized by title. Storage has 27 pages: ender chest pages 1 to 9 (indexes 0 to 8)
 * and backpack slots 1 to 18 (indexes 9 to 26).
 *
 * <ul>
 *   <li>{@code Storage} is the overview: ender chest pages in slots 9 to 17, backpacks in slots 27 to 44.
 *   <li>{@code Ender Chest (3/9)} and {@code Jumbo Backpack (Slot #2)} are pages: the first row holds navigation,
 *       the page's own slots start at slot 9.
 * </ul>
 */
public final class StorageScreens {
	public static final int PAGES = 27;
	public static final int ENDER_CHEST_PAGES = 9;
	public static final int BACKPACKS = 18;
	private static final Pattern ENDER_CHEST = Pattern.compile("^Ender Chest (?:✦ )?\\((\\d+)/\\d+\\)$");
	private static final Pattern BACKPACK = Pattern.compile("^.*Backpack (?:✦ )?\\(Slot #(\\d+)\\)$");

	/** What a screen title is: the overview, a page (with its index), or neither. */
	public record Kind(boolean overview, int page) {
		public static final Kind NONE = new Kind(false, -1);
		public static final Kind OVERVIEW = new Kind(true, -1);

		public boolean storage() {
			return overview || page >= 0;
		}
	}

	private StorageScreens() {
	}

	public static Kind kind(@Nullable String title) {
		if (title == null) {
			return Kind.NONE;
		}
		String trimmed = title.strip();
		if (trimmed.equals("Storage")) {
			return Kind.OVERVIEW;
		}
		Matcher enderChest = ENDER_CHEST.matcher(trimmed);
		if (enderChest.matches()) {
			int number = Integer.parseInt(enderChest.group(1));
			return number >= 1 && number <= ENDER_CHEST_PAGES ? new Kind(false, number - 1) : Kind.NONE;
		}
		Matcher backpack = BACKPACK.matcher(trimmed);
		if (backpack.matches()) {
			int number = Integer.parseInt(backpack.group(1));
			return number >= 1 && number <= BACKPACKS ? new Kind(false, ENDER_CHEST_PAGES + number - 1) : Kind.NONE;
		}
		return Kind.NONE;
	}

	public static boolean isEnderChest(int page) {
		return page < ENDER_CHEST_PAGES;
	}

	/** The page's number as players know it: ender chest page 3, backpack slot 2. */
	public static int number(int page) {
		return isEnderChest(page) ? page + 1 : page - ENDER_CHEST_PAGES + 1;
	}

	/** The command that opens a page, without the slash. */
	public static String command(int page) {
		return isEnderChest(page) ? "enderchest " + number(page) : "backpack " + number(page);
	}

	/** The page's slot in the overview, or -1. */
	public static int overviewSlot(int page) {
		return isEnderChest(page) ? 9 + page : 27 + page - ENDER_CHEST_PAGES;
	}
}
