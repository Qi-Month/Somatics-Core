package top.matcha.somatics.api.state;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

@Cancelable
public class EntityStateEnteredEvent extends Event {

	private final LivingEntity entity;
	private final ResourceLocation stateId;
	private int durationTicks;

	public EntityStateEnteredEvent(LivingEntity entity, ResourceLocation stateId, int durationTicks) {
		this.entity = Objects.requireNonNull(entity, "entity");
		this.stateId = Objects.requireNonNull(stateId, "stateId");
		this.durationTicks = EntityStateDefinition.validateDuration(durationTicks);
	}

	// 即将进入状态的目标实体.
	public LivingEntity getEntity() {
		return entity;
	}

	// 即将进入的状态 id.
	public ResourceLocation getStateId() {
		return stateId;
	}

	// 当前本次进入将采用的时长（-1 永久或非负 tick 数）; 可能已被其他监听者改写.
	public int getDurationTicks() {
		return durationTicks;
	}

	// 改写本次状态的初始时长并立即对后续监听者生效.
	public void setDurationTicks(int durationTicks) {
		this.durationTicks = EntityStateDefinition.validateDuration(durationTicks);
	}
}