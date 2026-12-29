package top.matcha.somatics.api.state;

import lombok.Getter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import java.util.Objects;

@Getter
@Cancelable
public class EntityStateEnteredEvent extends Event {
	// 即将进入状态的目标实体.
	private final LivingEntity entity;
	// 即将进入的状态 id.
	private final ResourceLocation stateId;
	// 当前本次进入将采用的时长（-1 永久或非负 tick 数）; 可能已被其他监听者改写.
	private int durationTicks;

	public EntityStateEnteredEvent(LivingEntity entity, ResourceLocation stateId, int durationTicks) {
		this.entity = Objects.requireNonNull(entity, "entity");
		this.stateId = Objects.requireNonNull(stateId, "stateId");
		this.durationTicks = EntityStateDefinition.validateDuration(durationTicks);
	}

	// 改写本次状态的初始时长并立即对后续监听者生效.
	public void setDurationTicks(int durationTicks) {
		this.durationTicks = EntityStateDefinition.validateDuration(durationTicks);
	}
}