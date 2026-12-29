package top.matcha.somatics.common.counter;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.Getter;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.counter.CombatCounterDefinition;
import top.matcha.somatics.api.counter.CombatCounterState;
import top.matcha.somatics.api.counter.CombatCounterTrigger;
import top.matcha.somatics.api.counter.CounterScope;
import top.matcha.somatics.api.counter.ThresholdRule;
import top.matcha.somatics.api.modifier.ModifierChain;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;

public class CombatCounterEngine {

	private CombatCounterEngine() {
	}

	// 计算应用修正器链后的单层抗性增量.
	public static double effectiveResistanceStep(ResourceLocation counterId, ThresholdRule rule, List<ModifierEntry> statModifiers) {
		Objects.requireNonNull(counterId, "counterId");
		Objects.requireNonNull(rule, "rule");
		Objects.requireNonNull(statModifiers, "statModifiers");
		ResourceLocation key = ModifierKeys.counterResistanceKey(counterId);
		double modified = ModifierChain.applyForKey(rule.resistanceStep(), statModifiers, key);
		if (!Double.isFinite(modified) || modified < 0.0D) {
			return 0.0D;
		}
		return modified;
	}

	// 计算含抗性层数与阈值修正器链的有效阈值.
	public static float effectiveThreshold(ResourceLocation counterId, ThresholdRule rule, int resistanceLayers, List<ModifierEntry> statModifiers) {
		Objects.requireNonNull(counterId, "counterId");
		Objects.requireNonNull(rule, "rule");
		Objects.requireNonNull(statModifiers, "statModifiers");
		double step = effectiveResistanceStep(counterId, rule, statModifiers);
		double base = rule.value() + step * Math.max(0, resistanceLayers);
		double modified = ModifierChain.applyForKey(base, statModifiers, ModifierKeys.counterThresholdKey(counterId));
		if (!Double.isFinite(modified)) {
			throw new IllegalArgumentException("Counter threshold modifier produced non-finite value for " + counterId);
		}
		return modified <= 0.0D ? 0.0F : (float) Math.min(Float.MAX_VALUE, modified);
	}

	// 对单个计数器执行一次增量积累并按阈值提交或保留.
	public static ApplyResult apply(CombatCounterStore store, UUID targetId, @Nullable ResourceLocation partId, ResourceLocation counterId, CombatCounterDefinition definition, float delta, List<ModifierEntry> statModifiers, boolean preview, TriggerListener listener) {
		Objects.requireNonNull(store, "store");
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(counterId, "counterId");
		Objects.requireNonNull(definition, "definition");
		Objects.requireNonNull(statModifiers, "statModifiers");
		Objects.requireNonNull(listener, "listener");
		if (!Float.isFinite(delta) || delta < 0.0F) {
			throw new IllegalArgumentException("Counter delta must be finite and >= 0, got " + delta);
		}
		if (definition.scope() == CounterScope.ENTITY && partId != null) {
			throw new IllegalArgumentException("Entity-scoped counter must not use partId");
		}
		if (definition.scope() == CounterScope.PART && partId == null) {
			throw new IllegalArgumentException("Part-scoped counter requires partId");
		}
		Optional<CombatCounterState> existing = store.get(targetId, partId, counterId);
		boolean hadEntry = existing.isPresent();
		float valueBefore = hadEntry ? existing.get().value() : definition.initialValue();
		int layersBefore = hadEntry ? existing.get().resistanceLayers() : 0;
		int delayBefore = hadEntry ? existing.get().decayDelayRemaining() : definition.decayDelayTicks();
		if (delta <= 0.0F) {
			return new ApplyResult(counterId, false, valueBefore, valueBefore, layersBefore, layersBefore, delayBefore, delayBefore, null);
		}
		double rawAfter = (double) valueBefore + delta;
		float reached = (float) Math.min(definition.maxValue(), Math.max(0.0D, rawAfter));
		int ruleIndex = -1;
		float effectiveThreshold = 0.0F;
		ThresholdRule triggeredRule = null;
		List<ThresholdRule> thresholds = definition.thresholds();
		for (int index = 0; index < thresholds.size(); index++) {
			ThresholdRule rule = thresholds.get(index);
			float threshold = effectiveThreshold(counterId, rule, layersBefore, statModifiers);
			if (reached >= threshold) {
				ruleIndex = index;
				effectiveThreshold = threshold;
				triggeredRule = rule;
				break;
			}
		}
		float finalValue = reached;
		int layersAfter = layersBefore;
		ResourceLocation triggeredAilment = null;
		if (triggeredRule != null) {
			CombatCounterTrigger trigger = new CombatCounterTrigger(definition.scope(), partId, counterId, triggeredRule, ruleIndex, valueBefore, reached, effectiveThreshold, layersBefore);
			listener.thresholdReached(trigger);
			boolean accepted = listener.ailmentTriggered(trigger);
			if (accepted) {
				if (triggeredRule.resetOnTrigger()) {
					finalValue = definition.initialValue();
				}
				layersAfter = Math.min(definition.maxResistanceLayers(), layersBefore + 1);
				triggeredAilment = triggeredRule.triggerId();
			}
		}
		int delayAfter = definition.decayDelayTicks();
		boolean changed = !hadEntry || finalValue != valueBefore || layersAfter != layersBefore || delayAfter != delayBefore;
		if (!preview) {
			if (finalValue == 0.0F && layersAfter == 0 && definition.initialValue() == 0.0F) {
				boolean removed = store.remove(targetId, partId, counterId);
				changed = changed || removed;
			} else if (changed) {
				store.put(targetId, partId, counterId, finalValue, layersAfter, delayAfter, definition);
			}
		}
		return new ApplyResult(counterId, changed, valueBefore, finalValue, layersBefore, layersAfter, delayBefore, delayAfter, triggeredAilment);
	}

	public interface TriggerListener {
		// 发布阈值达成事件, 不可取消.
		void thresholdReached(CombatCounterTrigger trigger);

		// 发布异常触发事件, 返回 false 表示被阻断或取消.
		boolean ailmentTriggered(CombatCounterTrigger trigger);
	}

	@Getter
	@Accessors(fluent = true)
	public static class ApplyResult {
		private final ResourceLocation counterId;
		private final boolean changed;
		private final float valueBefore;
		private final float valueAfter;
		private final int resistanceLayersBefore;
		private final int resistanceLayersAfter;
		private final int decayDelayBefore;
		private final int decayDelayAfter;
		private final @Nullable ResourceLocation triggeredAilment;

		// 一次计数器应用后的变更与触发结果.
		public ApplyResult(ResourceLocation counterId, boolean changed, float valueBefore, float valueAfter, int resistanceLayersBefore, int resistanceLayersAfter, int decayDelayBefore, int decayDelayAfter, @Nullable ResourceLocation triggeredAilment) {
			this.counterId = counterId;
			this.changed = changed;
			this.valueBefore = valueBefore;
			this.valueAfter = valueAfter;
			this.resistanceLayersBefore = resistanceLayersBefore;
			this.resistanceLayersAfter = resistanceLayersAfter;
			this.decayDelayBefore = decayDelayBefore;
			this.decayDelayAfter = decayDelayAfter;
			this.triggeredAilment = triggeredAilment;
		}
	}
}