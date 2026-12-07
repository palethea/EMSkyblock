package net.emskyblock.client.hud;

import java.util.Objects;

/** A HUD element's identity: the key its layout is saved under, and the language key of its name. */
public final class HudElementId {
	private final String configKey;
	private final String labelKey;

	private HudElementId(String configKey, String labelKey) {
		this.configKey = Objects.requireNonNull(configKey, "configKey");
		this.labelKey = Objects.requireNonNull(labelKey, "labelKey");
	}

	public static HudElementId of(String configKey, String labelKey) {
		return new HudElementId(configKey, labelKey);
	}

	public String labelKey() {
		return labelKey;
	}

	public String configKey() {
		return configKey;
	}

	@Override
	public boolean equals(Object other) {
		return this == other || other instanceof HudElementId id && configKey.equals(id.configKey);
	}

	@Override
	public int hashCode() {
		return configKey.hashCode();
	}

	@Override
	public String toString() {
		return configKey;
	}
}
