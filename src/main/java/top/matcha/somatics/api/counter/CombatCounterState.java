package top.matcha.somatics.api.counter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
public class CombatCounterState {
	private final CounterScope scope;
	private final @Nullable ResourceLocation partId;
	private final ResourceLocation counterId;
	private final float value;
	private final int resistanceLayers;
	private final int decayDelayRemaining;
	private final List<Float> effectiveThresholds;

	// 一份计数器只读快照, 含当前值、抗性层数与衰减延迟.
	public CombatCounterState(CounterScope scope, @Nullable ResourceLocation partId, ResourceLocation counterId, float value, int resistanceLayers, int decayDelayRemaining, List<Float> effectiveThresholds) {
		this.scope = Objects.requireNonNull(scope, "scope");
		if (scope == CounterScope.ENTITY && partId != null) {
			throw new IllegalArgumentException("Entity-scoped counter must not carry partId");
		}
		if (scope == CounterScope.PART && partId == null) {
			throw new IllegalArgumentException("Part-scoped counter requires partId");
		}
		this.partId = partId;
		this.counterId = Objects.requireNonNull(counterId, "counterId");
		if (!Float.isFinite(value) || value < 0.0F) {
			throw new IllegalArgumentException("Counter value must be finite and >= 0, got " + value);
		}
		if (resistanceLayers < 0) {
			throw new IllegalArgumentException("resistanceLayers must be >= 0, got " + resistanceLayers);
		}
		if (decayDelayRemaining < 0) {
			throw new IllegalArgumentException("decayDelayRemaining must be >= 0, got " + decayDelayRemaining);
		}
		Objects.requireNonNull(effectiveThresholds, "effectiveThresholds");
		List<Float> thresholdCopy = new ArrayList<>(effectiveThresholds.size());
		for (Float threshold : effectiveThresholds) {
			if (threshold == null || !Float.isFinite(threshold)) {
				throw new IllegalArgumentException("Effective threshold must be finite");
			}
			thresholdCopy.add(threshold);
		}
		this.value = value;
		this.resistanceLayers = resistanceLayers;
		this.decayDelayRemaining = decayDelayRemaining;
		this.effectiveThresholds = Collections.unmodifiableList(thresholdCopy);
	}

	// 构造不含派生阈值的内部账本快照.
	public CombatCounterState(CounterScope scope, @Nullable ResourceLocation partId, ResourceLocation counterId, float value, int resistanceLayers, int decayDelayRemaining) {
		this(scope, partId, counterId, value, resistanceLayers, decayDelayRemaining, List.of());
	}
}