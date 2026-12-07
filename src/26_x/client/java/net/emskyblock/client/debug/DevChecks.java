package net.emskyblock.client.debug;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.emskyblock.client.EMSkyblockClient;
import net.emskyblock.client.mixin.CreateWorldScreenInvoker;
import net.emskyblock.client.versioned.VersionedScreens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;

/**
 * Dev-only checks in a real game ({@code -PemskyblockChecks=true}): creates a fresh singleplayer world, runs each
 * {@link Step} in turn, logs every result and a summary line, and quits. The steps build what they need with
 * commands, such as a SkyBlock-like sidebar, so the parts that read the game are checked against the real thing.
 *
 * <p>The summary line is {@code EMSkyblock checks: <passed> passed, <failed> failed}; a failed check logs at
 * error level with what it expected.
 */
public final class DevChecks {
	private static final boolean ACTIVE = Boolean.getBoolean("emskyblock.checks");
	private static final String WORLD_NAME = "EMSkyblock Checks";
	/** Ticks the world gets after loading before the first step, so chunks and the player are in place. */
	private static final int WORLD_SETTLE_TICKS = 40;

	private static final List<Step> STEPS = new ArrayList<>();
	private static boolean worldRequested;
	private static boolean createPressed;
	private static int worldTicks;
	private static int stepIndex;
	private static int stepTicks;
	private static int passed;
	private static boolean grabbedReported;
	private static int failed;

	private DevChecks() {
	}

	public static boolean active() {
		return ACTIVE;
	}

	/**
	 * One check step. {@code setup} runs on its first tick; {@code verify} runs once {@code until} is true and at
	 * least {@code waitTicks} have passed, or after {@code timeoutTicks} at the latest, calling {@link #check} for
	 * each thing it checks.
	 */
	public record Step(String name, int waitTicks, int timeoutTicks, Predicate<Minecraft> until, Consumer<Minecraft> setup, Consumer<Minecraft> verify) {
		/** A step that waits a fixed number of ticks. */
		public Step(String name, int waitTicks, Consumer<Minecraft> setup, Consumer<Minecraft> verify) {
			this(name, waitTicks, waitTicks, client -> true, setup, verify);
		}
	}

	/** Adds steps; call before the game has loaded, from the class that owns what they check. */
	public static void add(Step step) {
		STEPS.add(step);
	}

	public static void check(boolean ok, String what) {
		if (ok) {
			passed++;
			EMSkyblockClient.LOGGER.info("EMSkyblock check passed: {}", what);
		} else {
			failed++;
			EMSkyblockClient.LOGGER.error("EMSkyblock check FAILED: {}", what);
		}
	}

	public static void checkEquals(Object expected, Object actual, String what) {
		check(java.util.Objects.equals(expected, actual), what + " (expected " + expected + ", got " + actual + ")");
	}

	/** Saves a screenshot into the run's screenshots folder, named {@code check-<name>.png}, to look at afterwards. */
	public static void screenshot(Minecraft client, String name) {
		Screenshot.grab(client.gameDirectory, "check-" + name + ".png", client.gameRenderer.mainRenderTarget(), 1, message -> {
		});
	}

	/** Runs a command as the player, who may use commands in the check world. */
	public static void command(Minecraft client, String command) {
		if (client.getConnection() != null) {
			client.getConnection().sendCommand(command);
		}
	}

	/** Call every client tick. */
	public static void tick(Minecraft client) {
		if (!ACTIVE) {
			return;
		}
		BackgroundLaunch.tick(client);
		if (client.level == null) {
			enterWorld(client);
			return;
		}
		if (++worldTicks < WORLD_SETTLE_TICKS) {
			return;
		}
		// The developer's cursor must stay free the whole run, also after screens close.
		if (BackgroundLaunch.active() && client.mouseHandler.isMouseGrabbed() && !grabbedReported) {
			grabbedReported = true;
			check(false, "the mouse stays free during the checks (grabbed at step " + stepIndex + ")");
		}
		if (stepIndex >= STEPS.size()) {
			EMSkyblockClient.LOGGER.info("EMSkyblock checks: {} passed, {} failed", passed, failed);
			client.stop();
			return;
		}
		Step step = STEPS.get(stepIndex);
		if (stepTicks == 0) {
			EMSkyblockClient.LOGGER.info("EMSkyblock check step: {}", step.name());
			run(() -> step.setup().accept(client), step.name() + " setup");
		}
		if (stepTicks >= step.timeoutTicks() || (stepTicks >= step.waitTicks() && step.until().test(client))) {
			run(() -> step.verify().accept(client), step.name());
			stepIndex++;
			stepTicks = 0;
		} else {
			stepTicks++;
		}
	}

	/** A step that throws counts as one failed check instead of ending the run. */
	private static void run(Runnable action, String what) {
		try {
			action.run();
		} catch (RuntimeException exception) {
			failed++;
			EMSkyblockClient.LOGGER.error("EMSkyblock check FAILED: {} threw", what, exception);
		}
	}

	private static void enterWorld(Minecraft client) {
		if (!client.isGameLoadFinished() || client.gui.overlay() != null) {
			return;
		}
		if (!worldRequested) {
			worldRequested = true;
			EMSkyblockClient.LOGGER.info("EMSkyblock checks are creating a test world.");
			CreateWorldScreen.openFresh(client, () -> {
			});
			return;
		}
		if (!createPressed && VersionedScreens.screen(client) instanceof CreateWorldScreen screen) {
			createPressed = true;
			screen.getUiState().setName(WORLD_NAME);
			screen.getUiState().setAllowCommands(true);
			((CreateWorldScreenInvoker) screen).emskyblock$onCreate();
		}
	}
}
