package net.emskyblock.client.hud;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.hud.editor.HudEditorScreen;
import net.emskyblock.client.versioned.VersionedScreens;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Every HUD element, where each one is, and drawing them. Saved positions, sizes and opacities live in the config
 * ({@link EMSkyblockConfig#hudLayout()}); while the HUD Layout editor is open its changes go to a draft here, which
 * Save writes to the config and Cancel drops.
 */
public final class HudLayout {
	public static final int SCALE_MIN = 25;
	public static final int SCALE_MAX = 300;
	private static final Identifier LAYER = Identifier.fromNamespaceAndPath(EMSkyblockClient.MOD_ID, "hud");

	/** Where an element is drawn: its position, size in percent, background opacity in percent. */
	public record Placement(int x, int y, int scale, int opacity) {
	}

	private static final List<HudElement> ELEMENTS = new ArrayList<>();
	private static final Map<HudElementId, Placement> DRAFT = new LinkedHashMap<>();

	private HudLayout() {
	}

	/** Draws the elements on the HUD, above vanilla's, every frame. */
	public static void registerLayer() {
		HudElementRegistry.addLast(LAYER, (context, tickCounter) -> render(context, Minecraft.getInstance()));
	}

	public static void register(HudElement element) {
		for (HudElement existing : ELEMENTS) {
			if (existing.id().equals(element.id())) {
				throw new IllegalStateException("HUD element already registered: " + element.id());
			}
		}
		ELEMENTS.add(element);
	}

	public static List<HudElement> elements() {
		return Collections.unmodifiableList(ELEMENTS);
	}

	public static @Nullable HudElement element(HudElementId id) {
		for (HudElement element : ELEMENTS) {
			if (element.id().equals(id)) {
				return element;
			}
		}
		return null;
	}

	private static void render(GuiGraphicsExtractor context, Minecraft client) {
		// The editor draws the elements itself, as previews it can move.
		if (VersionedScreens.screen(client) instanceof HudEditorScreen || VersionedScreens.hudHidden(client) || EMSkyblockClient.config() == null) {
			return;
		}
		int screenWidth = client.getWindow().getGuiScaledWidth();
		int screenHeight = client.getWindow().getGuiScaledHeight();
		for (HudElement element : ELEMENTS) {
			if (!element.visible(client)) {
				continue;
			}
			HudPlacement.PanelDimensions size = element.size(client, false);
			if (size.empty()) {
				continue;
			}
			Placement placement = saved(element, size, screenWidth, screenHeight);
			element.renderAt(context, client, placement.x(), placement.y(), placement.scale(), placement.opacity(), false);
		}
	}

	/** Where the element is saved, or its default spot, kept on the screen. */
	public static Placement saved(HudElement element, HudPlacement.PanelDimensions unscaled, int screenWidth, int screenHeight) {
		EMSkyblockConfig.HudLayoutEntry entry = EMSkyblockClient.config().hudLayout().get(element.id().configKey());
		int scale = entry != null && entry.scale() != null ? clampScale(entry.scale()) : 100;
		int opacity = entry != null && entry.opacity() != null ? clampOpacity(entry.opacity()) : element.defaultOpacityPercent();
		HudPlacement.PanelDimensions scaled = HudPlacement.scaled(unscaled, scale);
		HudPlacement.Position position = entry != null && entry.x() != null && entry.y() != null
			? new HudPlacement.Position(entry.x(), entry.y())
			: element.defaultPosition(screenWidth, screenHeight, scaled);
		position = clamp(position, scaled, screenWidth, screenHeight);
		return new Placement(position.x(), position.y(), scale, opacity);
	}

	public static HudPlacement.Position clamp(HudPlacement.Position position, HudPlacement.PanelDimensions scaled, int screenWidth, int screenHeight) {
		return new HudPlacement.Position(
			Math.clamp(position.x(), 0, Math.max(0, screenWidth - scaled.width())),
			Math.clamp(position.y(), 0, Math.max(0, screenHeight - scaled.height()))
		);
	}

	public static int clampScale(int scale) {
		return Math.clamp(scale, SCALE_MIN, SCALE_MAX);
	}

	public static int clampOpacity(int opacity) {
		return Math.clamp(opacity, 0, 100);
	}

	// ---- the editor's draft -----------------------------------------------------------------------

	/** Opens the HUD Layout editor over the current screen, starting its draft from the saved layout. */
	public static void openEditor(Minecraft client) {
		if (VersionedScreens.screen(client) instanceof HudEditorScreen) {
			return;
		}
		startDraft(client);
		client.gui.setScreen(new HudEditorScreen(VersionedScreens.screen(client)));
	}

	/** Copies the saved layout into the draft, each element where it's drawn now. */
	public static void startDraft(Minecraft client) {
		DRAFT.clear();
		int screenWidth = client.getWindow().getGuiScaledWidth();
		int screenHeight = client.getWindow().getGuiScaledHeight();
		for (HudElement element : ELEMENTS) {
			HudPlacement.PanelDimensions size = element.size(client, true);
			if (!size.empty()) {
				DRAFT.put(element.id(), saved(element, size, screenWidth, screenHeight));
			}
		}
	}

	public static Map<HudElementId, Placement> draft() {
		return DRAFT;
	}

	public static @Nullable Placement draft(@Nullable HudElementId id) {
		return id == null ? null : DRAFT.get(id);
	}

	public static void setDraft(HudElementId id, Placement placement) {
		DRAFT.put(id, new Placement(placement.x(), placement.y(), clampScale(placement.scale()), clampOpacity(placement.opacity())));
	}

	public static void setDraftPosition(HudElementId id, int x, int y) {
		Placement current = DRAFT.get(id);
		if (current != null) {
			DRAFT.put(id, new Placement(x, y, current.scale(), current.opacity()));
		}
	}

	public static void setDraftScale(HudElementId id, int scale) {
		Placement current = DRAFT.get(id);
		if (current != null) {
			DRAFT.put(id, new Placement(current.x(), current.y(), clampScale(scale), current.opacity()));
		}
	}

	public static void setDraftOpacity(HudElementId id, int opacity) {
		Placement current = DRAFT.get(id);
		if (current != null) {
			DRAFT.put(id, new Placement(current.x(), current.y(), current.scale(), clampOpacity(opacity)));
		}
	}

	/** Puts every element in the draft back at its default spot, size and opacity. */
	public static void resetDraft(Minecraft client, int screenWidth, int screenHeight) {
		for (HudElement element : ELEMENTS) {
			HudPlacement.PanelDimensions size = element.size(client, true);
			if (size.empty()) {
				continue;
			}
			HudPlacement.Position position = clamp(element.defaultPosition(screenWidth, screenHeight, size), size, screenWidth, screenHeight);
			DRAFT.put(element.id(), new Placement(position.x(), position.y(), 100, element.defaultOpacityPercent()));
		}
	}

	/** Writes the draft to the config and ends the editing. */
	public static void saveDraft() {
		EMSkyblockConfig config = EMSkyblockClient.config();
		for (Map.Entry<HudElementId, Placement> entry : DRAFT.entrySet()) {
			Placement placement = entry.getValue();
			config.setHudLayout(entry.getKey().configKey(), placement.x(), placement.y(), placement.scale(), placement.opacity());
		}
		DRAFT.clear();
	}

	public static void discardDraft() {
		DRAFT.clear();
	}
}
