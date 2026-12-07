package net.emskyblock.client.gui.hub;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.emskyblock.client.util.EMSkyblockTexts;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** One card of the settings screen: a feature with its switch, settings sheet, keybinds and screen. */
public final class HubFeature {
	/**
	 * The categories of the settings screen, in the order of their buttons. Each heading dot takes the
	 * theme's category color at its position, see {@code UiTheme.groupColor}.
	 */
	public enum Group {
		GENERAL(EMSkyblockTexts.HUB_GROUP_GENERAL, HubIcons.SPARKLES),
		DUNGEONS(EMSkyblockTexts.HUB_GROUP_DUNGEONS, HubIcons.SWORDS),
		SLAYERS(EMSkyblockTexts.HUB_GROUP_SLAYERS, HubIcons.FLAME),
		MINING(EMSkyblockTexts.HUB_GROUP_MINING, HubIcons.PICKAXE),
		FARMING(EMSkyblockTexts.HUB_GROUP_FARMING, HubIcons.TREE_PINE);

		private final String labelKey;
		private final Identifier icon;

		Group(String labelKey, Identifier icon) {
			this.labelKey = labelKey;
			this.icon = icon;
		}

		public String labelKey() {
			return labelKey;
		}

		public Identifier icon() {
			return icon;
		}
	}

	/** The icon on a feature's card and at the top of its sheet. */
	public enum Icon {
		BOX(HubIcons.BOX),
		CROWN(HubIcons.CROWN),
		EYE(HubIcons.EYE),
		FLAME(HubIcons.FLAME),
		GEM(HubIcons.GEM),
		HEART(HubIcons.HEART),
		KEYBOARD(HubIcons.KEYBOARD),
		MAP(HubIcons.MAP),
		MAP_PIN(HubIcons.MAP_PIN),
		MESSAGE_SQUARE(HubIcons.MESSAGE_SQUARE),
		MONITOR(HubIcons.MONITOR),
		PALETTE(HubIcons.PALETTE),
		PICKAXE(HubIcons.PICKAXE),
		SHIELD(HubIcons.SHIELD),
		SPARKLES(HubIcons.SPARKLES),
		STAR(HubIcons.STAR),
		SWORDS(HubIcons.SWORDS),
		TAG(HubIcons.TAG),
		TREE_PINE(HubIcons.TREE_PINE),
		TROPHY(HubIcons.TROPHY),
		WRENCH(HubIcons.WRENCH),
		ZAP(HubIcons.ZAP);

		private final Identifier texture;

		Icon(Identifier texture) {
			this.texture = texture;
		}

		public Identifier texture() {
			return texture;
		}
	}

	public record Toggle(BooleanSupplier getter, Consumer<Boolean> setter) {
	}

	private final String id;
	private final @Nullable HubCategory category;
	private final Group group;
	private final String titleKey;
	private final String descriptionKey;
	private final Icon icon;
	private final @Nullable Toggle toggle;
	private final @Nullable List<HubSettingRow> rows;
	private final @Nullable Runnable primaryAction;
	private final boolean primaryActionEnabled;
	private final @Nullable Runnable resetAction;
	private List<String> keyNames = List.of();
	private @Nullable String missingMod;
	private boolean hidden;

	public HubFeature(
		String id,
		@Nullable HubCategory category,
		Group group,
		String titleKey,
		String descriptionKey,
		Icon icon,
		@Nullable Toggle toggle,
		@Nullable List<HubSettingRow> rows,
		@Nullable Runnable primaryAction,
		boolean primaryActionEnabled,
		@Nullable Runnable resetAction
	) {
		this.id = id;
		this.category = category;
		this.group = group;
		this.titleKey = titleKey;
		this.descriptionKey = descriptionKey;
		this.icon = icon;
		this.toggle = toggle;
		this.rows = rows;
		this.primaryAction = primaryAction;
		this.primaryActionEnabled = primaryActionEnabled;
		this.resetAction = resetAction;
	}

	public String id() {
		return id;
	}

	/** Where the sheet's rows come from in {@link HubSettingsRegistry}, unless the feature lists its own {@link #rows()}. */
	public @Nullable HubCategory category() {
		return category;
	}

	public Group group() {
		return group;
	}

	public String titleKey() {
		return titleKey;
	}

	public String descriptionKey() {
		return descriptionKey;
	}

	public Icon icon() {
		return icon;
	}

	public @Nullable Toggle toggle() {
		return toggle;
	}

	public @Nullable List<HubSettingRow> rows() {
		return rows;
	}

	public @Nullable Runnable primaryAction() {
		return primaryAction;
	}

	public boolean primaryActionEnabled() {
		return primaryActionEnabled;
	}

	public @Nullable Runnable resetAction() {
		return resetAction;
	}

	/** Names of the feature's key mappings, such as {@code key.emskyblock.example}, listed in its settings sheet. */
	public List<String> keyNames() {
		return keyNames;
	}

	public HubFeature keys(String... names) {
		keyNames = List.of(names);
		return this;
	}

	/** The display name of a mod the feature needs that isn't installed, or null. */
	public @Nullable String missingMod() {
		return missingMod;
	}

	public HubFeature requiresMod(String modName, boolean loaded) {
		missingMod = loaded ? null : modName;
		return this;
	}

	/**
	 * The feature has no card, but its sheet can still be opened by id, as the menu settings are from the
	 * palette button.
	 */
	public boolean hidden() {
		return hidden;
	}

	public HubFeature hide() {
		hidden = true;
		return this;
	}

	public Component title() {
		return Component.translatable(titleKey);
	}

	public boolean matches(String query) {
		return HubFeatureCatalog.normalize(Component.translatable(titleKey).getString()).contains(query)
			|| HubFeatureCatalog.normalize(Component.translatable(descriptionKey).getString()).contains(query);
	}

	public static String normalize(String value) {
		return value == null ? "" : value.toLowerCase(Locale.ROOT).trim();
	}
}
