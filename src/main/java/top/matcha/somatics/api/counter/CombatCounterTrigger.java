package top.matcha.somatics.api.counter;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class CombatCounterTrigger {
	private final CounterScope scope;
	private final @Nullable ResourceLocation partId;
	private final ResourceLocation counterId;
	private final ThresholdRule rule;
	private final int ruleIndex;
	private final float valueBefore;
	private final float valueReached;
	private final float effectiveThreshold;
	private final int resistanceLayers;

	// 记录一次达到阈值的待处理触发信息.
	public CombatCounterTrigger(CounterScope scope, @Nullable ResourceLocation partId, ResourceLocation counterId, ThresholdRule rule, int ruleIndex, float valueBefore, float valueReached, float effectiveThreshold, int resistanceLayers) {
		this.scope = Objects.requireNonNull(scope, "scope");
		this.partId = partId;
		this.counterId = Objects.requireNonNull(counterId, "counterId");
		this.rule = Objects.requireNonNull(rule, "rule");
		this.ruleIndex = ruleIndex;
		this.valueBefore = valueBefore;
		this.valueReached = valueReached;
		this.effectiveThreshold = effectiveThreshold;
		this.resistanceLayers = resistanceLayers;
	}
}