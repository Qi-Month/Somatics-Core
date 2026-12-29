package top.matcha.somatics.api.state;

import lombok.Getter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;

import java.util.Objects;

@Getter
public class EntityStateTickEvent extends Event {
	private final LivingEntity entity;
	private final ResourceLocation stateId;
	private final int remainingTicks;

	public EntityStateTickEvent(LivingEntity entity, ResourceLocation stateId, int remainingTicks) {
		this.entity = Objects.requireNonNull(entity, "entity");
		this.stateId = Objects.requireNonNull(stateId, "stateId");
		if (remainingTicks < -1) {
			throw new IllegalArgumentException("Remaining ticks must be -1 or >= 0, got " + remainingTicks);
		}
		this.remainingTicks = remainingTicks;
	}
}