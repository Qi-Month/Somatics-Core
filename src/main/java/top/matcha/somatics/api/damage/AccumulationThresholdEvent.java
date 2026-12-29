package top.matcha.somatics.api.damage;

import java.util.Objects;
import lombok.Getter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.counter.CombatCounterTrigger;

@Getter
public class AccumulationThresholdEvent extends Event {
	private final @Nullable ResolutionContext context;
	private final @Nullable LivingEntity target;
	private final @Nullable ResourceLocation sourceId;
	private final ResourceLocation counterId;
	private final @Nullable CombatCounterTrigger trigger;
	private final float value;
	private final float valueBefore;
	private final float valueReached;
	private final float effectiveThreshold;
	private final int ruleIndex;
	private final int resistanceLayers;

	// 兼容旧构造的阈值达成通知事件.
	public AccumulationThresholdEvent(ResolutionContext context, ResourceLocation counterId, float value) {
		this.context = Objects.requireNonNull(context, "context");
		this.target = null;
		this.sourceId = null;
		this.counterId = Objects.requireNonNull(counterId, "counterId");
		this.trigger = null;
		if (!Float.isFinite(value)) {
			throw new IllegalArgumentException("Threshold value must be finite, got " + value);
		}
		this.value = value;
		this.valueBefore = value;
		this.valueReached = value;
		this.effectiveThreshold = value;
		this.ruleIndex = -1;
		this.resistanceLayers = 0;
	}

	// 由计数器引擎触发记录创建的阈值达成事件.
	public AccumulationThresholdEvent(@Nullable ResolutionContext context, @Nullable LivingEntity target, @Nullable ResourceLocation sourceId, CombatCounterTrigger trigger) {
		this.context = context;
		this.target = target;
		this.sourceId = sourceId;
		this.trigger = Objects.requireNonNull(trigger, "trigger");
		this.counterId = trigger.counterId();
		this.value = trigger.effectiveThreshold();
		this.valueBefore = trigger.valueBefore();
		this.valueReached = trigger.valueReached();
		this.effectiveThreshold = trigger.effectiveThreshold();
		this.ruleIndex = trigger.ruleIndex();
		this.resistanceLayers = trigger.resistanceLayers();
	}

	// 返回本次触发的异常标识.
	public @Nullable ResourceLocation getTriggerId() {
		if (trigger == null) {
			return null;
		}
		return trigger.rule().triggerId();
	}
}