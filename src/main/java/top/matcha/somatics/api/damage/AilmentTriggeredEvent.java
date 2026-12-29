package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;

public class AilmentTriggeredEvent extends Event {

	private final ResolutionContext context;
	private final ResourceLocation stateId;

	public AilmentTriggeredEvent(ResolutionContext context, ResourceLocation stateId) {
		this.context = Objects.requireNonNull(context, "context");
		this.stateId = Objects.requireNonNull(stateId, "stateId");
	}

	public ResolutionContext getContext() {
		return context;
	}

	public ResourceLocation getStateId() {
		return stateId;
	}
}