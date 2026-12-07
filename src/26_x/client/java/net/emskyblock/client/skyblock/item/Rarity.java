package net.emskyblock.client.skyblock.item;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** SkyBlock item rarities, lowest first, with the color Hypixel shows each in. */
public enum Rarity {
	COMMON("COMMON", 0xFFFFFFFF),
	UNCOMMON("UNCOMMON", 0xFF55FF55),
	RARE("RARE", 0xFF5555FF),
	EPIC("EPIC", 0xFFAA00AA),
	LEGENDARY("LEGENDARY", 0xFFFFAA00),
	MYTHIC("MYTHIC", 0xFFFF55FF),
	DIVINE("DIVINE", 0xFF55FFFF),
	SPECIAL("SPECIAL", 0xFFFF5555),
	VERY_SPECIAL("VERY SPECIAL", 0xFFFF5555),
	ULTIMATE("ULTIMATE", 0xFFAA0000),
	ADMIN("ADMIN", 0xFFAA0000);

	/**
	 * A rarity word in a lore line, all capitals as Hypixel writes it ({@code LEGENDARY DUNGEON SWORD}). Prose in
	 * descriptions isn't capitalized, so "a rare drop" doesn't match.
	 */
	private static final Pattern WORD = Pattern.compile("\\b(VERY SPECIAL|UNCOMMON|COMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|ULTIMATE|ADMIN)\\b");

	private final String label;
	private final int color;

	Rarity(String label, int color) {
		this.label = label;
		this.color = color;
	}

	/** The name as it appears in lore, such as {@code VERY SPECIAL}. */
	public String label() {
		return label;
	}

	/** The ARGB color. */
	public int color() {
		return color;
	}

	/**
	 * The rarity from an item's lore, read from the bottom, where Hypixel puts the rarity line. {@code lines} have
	 * their formatting removed. Null when no line names one.
	 */
	public static @Nullable Rarity fromLore(List<String> lines) {
		for (int i = lines.size() - 1; i >= 0; i--) {
			Matcher matcher = WORD.matcher(lines.get(i));
			if (matcher.find()) {
				return fromLabel(matcher.group(1));
			}
		}
		return null;
	}

	/** The rarity for a name such as {@code LEGENDARY} or {@code VERY_SPECIAL}; null if it isn't one. */
	public static @Nullable Rarity fromLabel(@Nullable String label) {
		if (label == null) {
			return null;
		}
		String normalized = label.strip().replace('_', ' ');
		for (Rarity rarity : values()) {
			if (rarity.label.equalsIgnoreCase(normalized)) {
				return rarity;
			}
		}
		return null;
	}
}
