package net.emskyblock.client.skyblock.repo;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A crafting recipe from the NEU repo: a 3×3 grid of ingredients, row by row ({@code A1 A2 A3}, {@code B1 ...}),
 * and how many of the item it makes.
 *
 * @param grid nine slots, null where a slot is empty
 * @param outputId the NEU ID of what it makes
 * @param outputCount how many it makes
 */
public record NeuRecipe(List<@Nullable Ingredient> grid, String outputId, int outputCount) {
	private static final String[] SLOTS = {"A1", "A2", "A3", "B1", "B2", "B3", "C1", "C2", "C3"};

	/** An ingredient: a NEU ID and how many. */
	public record Ingredient(String id, int count) {
		/** Parses NEU's {@code ID:count} form; null for an empty slot. */
		static @Nullable Ingredient parse(@Nullable String value) {
			if (value == null || value.isBlank()) {
				return null;
			}
			int colon = value.lastIndexOf(':');
			if (colon < 0) {
				return new Ingredient(value, 1);
			}
			try {
				return new Ingredient(value.substring(0, colon), (int) Math.round(Double.parseDouble(value.substring(colon + 1))));
			} catch (NumberFormatException exception) {
				return new Ingredient(value.substring(0, colon), 1);
			}
		}
	}

	/** Every ingredient with the total count needed, in grid order. */
	public Map<String, Integer> totals() {
		Map<String, Integer> totals = new LinkedHashMap<>();
		for (Ingredient ingredient : grid) {
			if (ingredient != null) {
				totals.merge(ingredient.id(), ingredient.count(), Integer::sum);
			}
		}
		return totals;
	}

	static @Nullable NeuRecipe parseCrafting(JsonObject json, String itemId) {
		List<@Nullable Ingredient> grid = new ArrayList<>(Collections.nCopies(SLOTS.length, null));
		boolean any = false;
		for (int i = 0; i < SLOTS.length; i++) {
			Ingredient ingredient = Ingredient.parse(NeuItem.string(json, SLOTS[i]));
			grid.set(i, ingredient);
			any |= ingredient != null;
		}
		if (!any) {
			return null;
		}
		String output = NeuItem.string(json, "overrideOutputId");
		int count = 1;
		String countText = NeuItem.string(json, "count");
		if (countText != null) {
			try {
				count = Math.max(1, (int) Math.round(Double.parseDouble(countText)));
			} catch (NumberFormatException ignored) {
				count = 1;
			}
		}
		return new NeuRecipe(Collections.unmodifiableList(grid), output == null ? itemId : output, count);
	}
}
