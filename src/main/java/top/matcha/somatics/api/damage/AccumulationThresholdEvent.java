package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;

public class AccumulationThresholdEvent extends Event {

	private final ResolutionContext context;
	private final ResourceLocation counterId;
	private final float value;

	public AccumulationThresholdEvent(ResolutionContext context, ResourceLocation counterId, float value) {
		this.context = Objects.requireNonNull(context, "context");
		this.counterId = Objects.requireNonNull(counterId, "counterId");
		if (!Float.isFinite(value)) {
			throw new IllegalArgumentException("Threshold value must be finite, got " + value);
		}
		this.value = value;
	}

	public ResolutionContext getContext() {
		return context;
	}

	public ResourceLocation getCounterId() {
		return counterId;
	}

	public float getValue() {
		return value;
	}
}