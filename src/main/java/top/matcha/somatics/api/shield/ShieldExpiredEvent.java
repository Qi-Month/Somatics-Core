package top.matcha.somatics.api.shield;

import java.util.Objects;
import java.util.UUID;
import net.minecraftforge.eventbus.api.Event;

public class ShieldExpiredEvent extends Event {

	private final UUID targetId;
	private final ShieldSpec spec;

	public ShieldExpiredEvent(UUID targetId, ShieldSpec spec) {
		this.targetId = Objects.requireNonNull(targetId, "targetId");
		this.spec = Objects.requireNonNull(spec, "spec");
	}

	public UUID getTargetId() {
		return targetId;
	}

	public ShieldSpec getSpec() {
		return spec;
	}

	public net.minecraft.resources.ResourceLocation getSourceId() {
		return spec.sourceId();
	}
}