package net.emskyblock.client.skyblock;

import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Reads values out of the SkyBlock sidebar's lines, which have their formatting codes removed already. Pure
 * functions over strings, so they can be checked without a game.
 */
public final class SidebarParser {
	/**
	 * The marks in front of the area line. Hypixel draws them with private-use glyphs from its resource pack now
	 * ({@code U+E067}, {@code U+E020} in the Rift); older clients see {@code ⏣} and {@code ф}.
	 */
	private static final String AREA_MARKS = "⏣ф";
	private static final Pattern PURSE = Pattern.compile("(?:Purse|Piggy): ([\\d,]+(?:\\.\\d+)?)");
	private static final Pattern BITS = Pattern.compile("Bits: ([\\d,]+)");
	/** Sidebar lines sometimes hide team-name padding in them, such as emoji or formatting leftovers. */
	private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cf}\\p{So}&&[^" + AREA_MARKS + "]]");

	private SidebarParser() {
	}

	/** The line with its invisible padding removed and trimmed. */
	public static String clean(String line) {
		return INVISIBLE.matcher(line).replaceAll("").strip();
	}

	/** The area from the {@code ⏣ Village} line, or null when there is none. */
	public static @Nullable String area(List<String> lines) {
		for (String raw : lines) {
			String line = clean(raw);
			if (!line.isEmpty() && AREA_MARKS.indexOf(line.charAt(0)) >= 0) {
				String area = line.substring(1).strip();
				return area.isEmpty() ? null : area;
			}
		}
		return null;
	}

	/** The coins in the purse (the sidebar says Piggy instead on some profiles), if the sidebar shows them. */
	public static OptionalDouble purse(List<String> lines) {
		for (String line : lines) {
			Matcher matcher = PURSE.matcher(clean(line));
			if (matcher.find()) {
				try {
					return OptionalDouble.of(Double.parseDouble(matcher.group(1).replace(",", "")));
				} catch (NumberFormatException ignored) {
					return OptionalDouble.empty();
				}
			}
		}
		return OptionalDouble.empty();
	}

	public static OptionalInt bits(List<String> lines) {
		for (String line : lines) {
			Matcher matcher = BITS.matcher(clean(line));
			if (matcher.find()) {
				try {
					return OptionalInt.of(Integer.parseInt(matcher.group(1).replace(",", "")));
				} catch (NumberFormatException ignored) {
					return OptionalInt.empty();
				}
			}
		}
		return OptionalInt.empty();
	}

	/** Whether the sidebar's title is SkyBlock's, for when the Mod API hasn't said yet. */
	public static boolean isSkyblockTitle(@Nullable String title) {
		return title != null && clean(title).toUpperCase(java.util.Locale.ROOT).replace(" ", "").contains("SKYBLOCK");
	}
}
