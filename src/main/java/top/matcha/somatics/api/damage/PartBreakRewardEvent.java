package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;

public class PartBreakRewardEvent extends Event {

	private final ResolutionContext context;
	private final ResourceLocation partId;

	public PartBreakRewardEvent(ResolutionContext context, ResourceLocation partId) {
		this.context = Objects.requireNonNull(context, "context");
		this.partId = Objects.requireNonNull(partId, "partId");
	}

	public ResolutionContext getContext() {
		return context;
	}

	public ResourceLocation getPartId() {
		return partId;
	}
}