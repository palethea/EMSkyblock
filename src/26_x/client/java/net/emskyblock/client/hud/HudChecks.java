package net.emskyblock.client.hud;

import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.config.EMSkyblockConfig;
import net.emskyblock.client.debug.DevChecks;
import net.emskyblock.client.hud.editor.HudEditorScreen;
import net.emskyblock.client.versioned.VersionedScreens;

import static net.emskyblock.client.debug.DevChecks.check;
import static net.emskyblock.client.debug.DevChecks.checkEquals;

/** Dev checks for the HUD elements, their saved layout and the HUD Layout editor, on the check run's pretend Hub. */
public final class HudChecks {
	private HudChecks() {
	}

	public static void register() {
		if (!DevChecks.active()) {
			return;
		}
		DevChecks.add(new DevChecks.Step("SkyBlock Info on the HUD", 10, client -> {
			EMSkyblockClient.config().setInfoHud(true);
		}, client -> {
			HudElement info = HudLayout.element(SkyblockInfoHud.ID);
			check(info != null, "the SkyBlock Info element is registered");
			if (info != null) {
				check(info.visible(client), "it shows in SkyBlock");
				check(!info.size(client, false).empty(), "it has a size (" + info.size(client, false) + ")");
			}
			DevChecks.screenshot(client, "hud-skyblock-info");
		}));

		DevChecks.add(new DevChecks.Step("turning SkyBlock Info off hides it", 0, client -> {
		}, client -> {
			HudElement info = HudLayout.element(SkyblockInfoHud.ID);
			EMSkyblockClient.config().setInfoHud(false);
			check(info != null && !info.visible(client), "switched off, it doesn't show");
			EMSkyblockClient.config().setInfoHud(true);
			EMSkyblockClient.config().setInfoHudBits(false);
			int withoutBits = info == null ? 0 : info.size(client, false).height();
			EMSkyblockClient.config().setInfoHudBits(true);
			int withBits = info == null ? 0 : info.size(client, false).height();
			check(withoutBits > 0 && withoutBits < withBits, "turning a line off makes it shorter (" + withoutBits + " < " + withBits + ")");
		}));

		DevChecks.add(new DevChecks.Step("saving a layout", 0, client -> {
		}, client -> {
			HudLayout.startDraft(client);
			check(HudLayout.draft(SkyblockInfoHud.ID) != null, "the editor's draft has the element");
			HudLayout.setDraftPosition(SkyblockInfoHud.ID, 50, 60);
			HudLayout.setDraftScale(SkyblockInfoHud.ID, 150);
			HudLayout.setDraftOpacity(SkyblockInfoHud.ID, 40);
			HudLayout.saveDraft();
			EMSkyblockConfig.HudLayoutEntry entry = EMSkyblockClient.config().hudLayout().get(SkyblockInfoHud.ID.configKey());
			checkEquals(new EMSkyblockConfig.HudLayoutEntry(50, 60, 150, 40), entry, "the saved entry");
			HudElement info = HudLayout.element(SkyblockInfoHud.ID);
			if (info != null) {
				HudLayout.Placement placement = HudLayout.saved(info, info.size(client, false), client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
				checkEquals(new HudLayout.Placement(50, 60, 150, 40), placement, "the HUD draws it where it was saved");
				HudPlacement.PanelDimensions scaled = HudPlacement.scaled(info.size(client, false), 150);
				HudLayout.Placement small = HudLayout.saved(info, info.size(client, false), scaled.width() + 20, scaled.height() + 20);
				check(small.x() + scaled.width() <= scaled.width() + 20 && small.y() + scaled.height() <= scaled.height() + 20, "on a smaller screen it's kept on screen (" + small + ")");
			}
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
			HudLayout.setDraftPosition(SkyblockInfoHud.ID, 5, 5);
			if (VersionedScreens.screen(client) != null) {
				VersionedScreens.screen(client).onClose();
			}
		}, client -> {
			check(!(VersionedScreens.screen(client) instanceof HudEditorScreen), "Esc closed the editor");
			EMSkyblockConfig.HudLayoutEntry entry = EMSkyblockClient.config().hudLayout().get(SkyblockInfoHud.ID.configKey());
			checkEquals(50, entry == null ? null : entry.x(), "a cancelled move isn't saved");
			check(HudLayout.draft().isEmpty(), "the draft is dropped");
		}));
	}
}
