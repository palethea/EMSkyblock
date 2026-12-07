package net.emskyblock.client.debug;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Applies the background test launch mixins (window hidden and never focused, cursor never touched) only in those
 * launches. In a normal
 * game they'd do nothing anyway, and EMUtils carries the same redirect of the window-show call; two redirects of
 * one call crash the game, so EMSkyblock's must not be there when it isn't needed.
 */
public final class DevMixinPlugin implements IMixinConfigPlugin {
	private static final boolean BACKGROUND_LAUNCH = Boolean.getBoolean("emskyblock.backgroundLaunch");
	/** A test launch where EMUtils hides the window, see {@code -PemskyblockWithEmutils}; the cursor still has to be left alone. */
	private static final boolean EMUTILS_BACKGROUND_LAUNCH = Boolean.getBoolean("emutils.backgroundLaunch");

	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (mixinClassName.contains(".BackgroundCursor")) {
			return BACKGROUND_LAUNCH || EMUTILS_BACKGROUND_LAUNCH;
		}
		return BACKGROUND_LAUNCH || !mixinClassName.contains(".BackgroundWindow");
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
