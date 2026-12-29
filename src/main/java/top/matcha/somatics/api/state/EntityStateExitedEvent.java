package top.matcha.somatics.api.state;

import lombok.Getter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;

import java.util.Objects;

@Getter
public class EntityStateExitedEvent extends Event {
	// 刚刚退出状态的目标实体.
	private final LivingEntity entity;
	// 刚刚退出的状态 id.
	private final ResourceLocation stateId;
	// 本次退出的原因.
	private final StateExitReason reason;

	public EntityStateExitedEvent(LivingEntity entity, ResourceLocation stateId, StateExitReason reason) {
		this.entity = Objects.requireNonNull(entity, "entity");
		this.stateId = Objects.requireNonNull(stateId, "stateId");
		this.reason = Objects.requireNonNull(reason, "reason");
	}

}