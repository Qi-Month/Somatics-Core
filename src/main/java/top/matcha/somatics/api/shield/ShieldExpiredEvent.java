package top.matcha.somatics.api.shield;

import lombok.Getter;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;

import java.util.Objects;
import java.util.UUID;

@Getter
public class ShieldExpiredEvent extends Event {
	private final UUID targetId;
	private final ShieldSpec spec;

	public ShieldExpiredEvent(UUID targetId, ShieldSpec spec) {
		this.targetId = Objects.requireNonNull(targetId, "targetId");
		this.spec = Objects.requireNonNull(spec, "spec");
	}

	public ResourceLocation getSourceId() {
		return spec.sourceId();
	}
}