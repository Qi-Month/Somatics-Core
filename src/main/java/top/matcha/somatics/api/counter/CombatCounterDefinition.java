package top.matcha.somatics.api.counter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class CombatCounterDefinition {
	public static final float DEFAULT_MAX_VALUE = 1000.0F;
	public static final int UNBOUNDED_RESISTANCE_LAYERS = Integer.MAX_VALUE;

	private final CounterScope scope;
	private final float initialValue;
	private final float maxValue;
	private final float decayPerTick;
	private final int decayDelayTicks;
	private final int maxResistanceLayers;
	private final int priority;
	private final List<CounterGainRule> gainRules;
	private final List<ThresholdRule> thresholds;

	// 定义通用受击计数器的作用域、数值与阈值规则.
	public CombatCounterDefinition(CounterScope scope, float initialValue, float maxValue, float decayPerTick, int decayDelayTicks, int maxResistanceLayers, int priority, List<CounterGainRule> gainRules, List<ThresholdRule> thresholds) {
		this.scope = Objects.requireNonNull(scope, "scope");
		if (!Float.isFinite(initialValue) || initialValue < 0.0F) {
			throw new IllegalArgumentException("Counter initialValue must be finite and >= 0, got " + initialValue);
		}
		if (!Float.isFinite(maxValue) || maxValue <= 0.0F || maxValue < initialValue) {
			throw new IllegalArgumentException("Counter maxValue must be finite and >= initialValue, got " + maxValue);
		}
		if (!Float.isFinite(decayPerTick) || decayPerTick < 0.0F) {
			throw new IllegalArgumentException("Counter decayPerTick must be finite and >= 0, got " + decayPerTick);
		}
		if (decayDelayTicks < 0) {
			throw new IllegalArgumentException("Counter decayDelayTicks must be >= 0, got " + decayDelayTicks);
		}
		if (maxResistanceLayers < 0) {
			throw new IllegalArgumentException("Counter maxResistanceLayers must be >= 0, got " + maxResistanceLayers);
		}
		Objects.requireNonNull(gainRules, "gainRules");
		List<CounterGainRule> ruleCopy = new ArrayList<>(gainRules.size());
		for (CounterGainRule rule : gainRules) {
			ruleCopy.add(Objects.requireNonNull(rule, "gain rule"));
		}
		Objects.requireNonNull(thresholds, "thresholds");
		List<ThresholdRule> thresholdCopy = new ArrayList<>(thresholds.size());
		for (ThresholdRule threshold : thresholds) {
			thresholdCopy.add(Objects.requireNonNull(threshold, "threshold rule"));
		}
		thresholdCopy.sort(Comparator.comparingDouble(ThresholdRule::value));
		for (int index = 1; index < thresholdCopy.size(); index++) {
			if (Float.compare(thresholdCopy.get(index - 1).value(), thresholdCopy.get(index).value()) == 0) {
				throw new IllegalArgumentException("Duplicate counter threshold value: " + thresholdCopy.get(index).value());
			}
		}
		this.initialValue = initialValue;
		this.maxValue = maxValue;
		this.decayPerTick = decayPerTick;
		this.decayDelayTicks = decayDelayTicks;
		this.maxResistanceLayers = maxResistanceLayers;
		this.priority = priority;
		this.gainRules = Collections.unmodifiableList(ruleCopy);
		this.thresholds = Collections.unmodifiableList(thresholdCopy);
	}

	// 使用默认上限、无抗性层限制与零优先级的简化构造.
	public CombatCounterDefinition(CounterScope scope, float decayPerTick, int decayDelayTicks, List<CounterGainRule> gainRules, List<ThresholdRule> thresholds) {
		this(scope, 0.0F, DEFAULT_MAX_VALUE, decayPerTick, decayDelayTicks, UNBOUNDED_RESISTANCE_LAYERS, 0, gainRules, thresholds);
	}
}