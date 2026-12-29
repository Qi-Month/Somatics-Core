package top.matcha.somatics.api.state;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;

public class EntityStateExitedEvent extends Event {

	private final LivingEntity entity;
	private final ResourceLocation stateId;
	private final StateExitReason reason;

	public EntityStateExitedEvent(LivingEntity entity, ResourceLocation stateId, StateExitReason reason) {
		this.entity = Objects.requireNonNull(entity, "entity");
		this.stateId = Objects.requireNonNull(stateId, "stateId");
		this.reason = Objects.requireNonNull(reason, "reason");
	}

	// 刚刚退出状态的目标实体.
	public LivingEntity getEntity() {
		return entity;
	}

	// 刚刚退出的状态 id.
	public ResourceLocation getStateId() {
		return stateId;
	}

	// 本次退出的原因.
	public StateExitReason getReason() {
		return reason;
	}
}