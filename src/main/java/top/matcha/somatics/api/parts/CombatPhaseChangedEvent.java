package top.matcha.somatics.api.parts;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

public class CombatPhaseChangedEvent extends Event {
	private final LivingEntity entity;
	private final @Nullable ResourceLocation oldPhaseId;
	private final @Nullable ResourceLocation newPhaseId;

	// 构造阶段切换后的不可取消通知事件.
	public CombatPhaseChangedEvent(LivingEntity entity, @Nullable ResourceLocation oldPhaseId,
			@Nullable ResourceLocation newPhaseId) {
		this.entity = Objects.requireNonNull(entity, "entity");
		this.oldPhaseId = oldPhaseId;
		this.newPhaseId = newPhaseId;
	}

	// 返回发生阶段切换的实体.
	public LivingEntity getEntity() {
		return entity;
	}

	// 返回切换前的阶段 id，无阶段时为空.
	public @Nullable ResourceLocation getOldPhaseId() {
		return oldPhaseId;
	}

	// 返回切换后的阶段 id，无阶段时为空.
	public @Nullable ResourceLocation getNewPhaseId() {
		return newPhaseId;
	}
}