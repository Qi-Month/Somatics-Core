package top.matcha.somatics.api.damage;

import java.util.Objects;
import lombok.Getter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.counter.CombatCounterTrigger;

@Getter
@Cancelable
public class AilmentTriggeredEvent extends Event {
	private final @Nullable ResolutionContext context;
	private final @Nullable LivingEntity target;
	private final @Nullable ResourceLocation sourceId;
	private final ResourceLocation counterId;
	private final ResourceLocation ailmentId;
	private final @Nullable CombatCounterTrigger trigger;
	private final float valueBefore;
	private final float valueReached;
	private final float effectiveThreshold;
	private final int ruleIndex;
	private final int resistanceLayers;

	// 兼容旧构造的异常触发事件, 取消表示受阻保留积蓄.
	public AilmentTriggeredEvent(ResolutionContext context, ResourceLocation stateId) {
		this.context = Objects.requireNonNull(context, "context");
		this.target = null;
		this.sourceId = null;
		this.counterId = Objects.requireNonNull(stateId, "stateId");
		this.ailmentId = stateId;
		this.trigger = null;
		this.valueBefore = 0.0F;
		this.valueReached = 0.0F;
		this.effectiveThreshold = 0.0F;
		this.ruleIndex = -1;
		this.resistanceLayers = 0;
	}

	// 由计数器引擎触发记录创建的异常触发事件.
	public AilmentTriggeredEvent(@Nullable ResolutionContext context, @Nullable LivingEntity target, @Nullable ResourceLocation sourceId, CombatCounterTrigger trigger) {
		this.context = context;
		this.target = target;
		this.sourceId = sourceId;
		this.trigger = Objects.requireNonNull(trigger, "trigger");
		this.counterId = trigger.counterId();
		this.ailmentId = trigger.rule().triggerId();
		this.valueBefore = trigger.valueBefore();
		this.valueReached = trigger.valueReached();
		this.effectiveThreshold = trigger.effectiveThreshold();
		this.ruleIndex = trigger.ruleIndex();
		this.resistanceLayers = trigger.resistanceLayers();
	}

	// 兼容旧 getter：异常并非实体状态, 返回触发标识.
	public ResourceLocation getStateId() {
		return ailmentId;
	}
}