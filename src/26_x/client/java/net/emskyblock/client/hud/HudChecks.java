package net.emskyblock.client.hud;

import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.debug.DevChecks;
import net.emskyblock.client.debug.UiSnapshot;
import net.emskyblock.client.gui.ui.UiShapes;
import net.emskyblock.client.gui.ui.UiText;
import net.emskyblock.client.gui.ui.UiTheme;
import net.emskyblock.client.hud.editor.HudEditorScreen;
import net.emskyblock.client.versioned.VersionedScreens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import static net.emskyblock.client.debug.DevChecks.check;
import static net.emskyblock.client.debug.DevChecks.checkEquals;

/**
 * Dev checks for the HUD system, its saved layout and the HUD Layout editor. They use a test element that only
 * dev check and UI snapshot runs register, so the system is checked before any feature has an element.
 */
public final class HudChecks {
	private static final HudElementId TEST_ID = HudElementId.of("dev_test", "emskyblock.dev.hud_test");

	private HudChecks() {
	}

	/** A plain box with a label; {@link #shown} decides whether it's on the HUD. */
	private static final class TestElement extends HudElement {
		private boolean shown = true;

		private TestElement() {
			super(TEST_ID);
		}

		@Override
		public HudPlacement.PanelDimensions size(Minecraft client, boolean preview) {
			return new HudPlacement.PanelDimensions(90, 24);
		}

		@Override
		public HudPlacement.Position defaultPosition(int screenWidth, int screenHeight, HudPlacement.PanelDimensions dimensions) {
			return HudPlacement.Anchor.TOP_LEFT.place(screenWidth, screenHeight, dimensions);
		}

		@Override
		public boolean visible(Minecraft client) {
			return shown;
		}

		@Override
		public void render(GuiGraphicsExtractor context, Minecraft client, boolean preview, float backgroundOpacity) {
			UiShapes.roundedRect(context, 0, 0, 90, 24, 6, UiTheme.fade(0xFF101413, backgroundOpacity));
			UiText.drawCentered(context, client.font, Component.literal("Test element"), UiText.Size.LABEL, 8, 12, 0xFFF2F5F3);
		}
	}

	public static void register() {
		if (!DevChecks.active() && !UiSnapshot.active()) {
			return;
		}
		TestElement test = new TestElement();
		HudLayout.register(test);
		if (!DevChecks.active()) {
			return;
		}

		DevChecks.add(new DevChecks.Step("a HUD element on the HUD", 10, client -> {
		}, client -> {
			check(HudLayout.element(TEST_ID) == test, "the test element is registered");
			DevChecks.screenshot(client, "hud-element");
			test.shown = false;
			check(!test.visible(client), "an element can hide itself");
			test.shown = true;
		}));

		DevChecks.add(new DevChecks.Step("saving a layout", 0, client -> {
		}, client -> {
			HudLayout.startDraft(client);
			check(HudLayout.draft(TEST_ID) != null, "the editor's draft has the element");
			HudLayout.setDraftPosition(TEST_ID, 50, 60);
			HudLayout.setDraftScale(TEST_ID, 150);
			HudLayout.setDraftOpacity(TEST_ID, 40);
			HudLayout.saveDraft();
			EMSkyblockConfig.HudLayoutEntry entry = EMSkyblockClient.config().hudLayout().get(TEST_ID.configKey());
			checkEquals(new EMSkyblockConfig.HudLayoutEntry(50, 60, 150, 40), entry, "the saved entry");
			int screenWidth = client.getWindow().getGuiScaledWidth();
			int screenHeight = client.getWindow().getGuiScaledHeight();
			checkEquals(new HudLayout.Placement(50, 60, 150, 40), HudLayout.saved(test, test.size(client, false), screenWidth, screenHeight), "the HUD draws it where it was saved");
			HudPlacement.PanelDimensions scaled = HudPlacement.scaled(test.size(client, false), 150);
			HudLayout.Placement small = HudLayout.saved(test, test.size(client, false), scaled.width() + 20, scaled.height() + 20);
			check(small.x() + scaled.width() <= scaled.width() + 20 && small.y() + scaled.height() <= scaled.height() + 20, "on a smaller screen it's kept on screen (" + small + ")");
			DevChecks.screenshot(client, "hud-moved-and-scaled");
		}));

		DevChecks.add(new DevChecks.Step("the HUD Layout editor", 15, client -> HudLayout.openEditor(client), client -> {
			check(VersionedScreens.screen(client) instanceof HudEditorScreen, "the editor opened");
			if (VersionedScreens.screen(client) instanceof HudEditorScreen editor) {
				editor.selectFirstForSnapshot();
			}
		}));

		DevChecks.add(new DevChecks.Step("cancelling the editor keeps the layout", 10, client -> {
			DevChecks.screenshot(client, "hud-editor");
			HudLayout.setDraftPosition(TEST_ID, 5, 5);
			if (VersionedScreens.screen(client) != null) {
				VersionedScreens.screen(client).onClose();
			}
		}, client -> {
			check(!(VersionedScreens.screen(client) instanceof HudEditorScreen), "closing cancels the editor");
			EMSkyblockConfig.HudLayoutEntry entry = EMSkyblockClient.config().hudLayout().get(TEST_ID.configKey());
			checkEquals(50, entry == null ? null : entry.x(), "a cancelled move isn't saved");
			check(HudLayout.draft().isEmpty(), "the draft is dropped");
		}));
	}
}
