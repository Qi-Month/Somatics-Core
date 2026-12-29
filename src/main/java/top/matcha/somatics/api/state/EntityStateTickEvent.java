package top.matcha.somatics.api.state;

import lombok.Getter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;

import java.util.Objects;

@Getter
public class EntityStateTickEvent extends Event {
	/**
	 * 当前处于该状态的实体.
	 */
	private final LivingEntity entity;
	/**
	 * 当前活跃状态 id.
	 */
	private final ResourceLocation stateId;
	/**
	 * 本次扣减前的剩余时长（-1 永久或非负 tick 数）; 监听者可通过状态 API
	 */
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