package top.matcha.somatics.api.counter;

import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.common.counter.CombatCounterClientCache;
import top.matcha.somatics.common.counter.CombatCounterEngine;
import top.matcha.somatics.common.counter.CombatCounterRuntime;

public class CombatCounterApi {

	private CombatCounterApi() {
	}

	// 读取目标实体级计数器当前值.
	public static float getValue(LivingEntity target, ResourceLocation counterId) {
		return getState(target, counterId).value();
	}

	// 读取目标指定逻辑部位计数器当前值.
	public static float getValue(LivingEntity target, ResourceLocation partId, ResourceLocation counterId) {
		return getState(target, partId, counterId).value();
	}

	// 读取目标实体级计数器完整状态.
	public static CombatCounterState getState(LivingEntity target, ResourceLocation counterId) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(counterId, "counterId");
		CombatCounterDefinition definition = CombatCounterRuntime.requireDefinition(counterId);
		validateScope(definition, null);
		if (target.level().isClientSide()) {
			return CombatCounterClientCache.stateOrDefault(target.getId(), definition, null, counterId);
		}
		return CombatCounterRuntime.stateOf(target, null, counterId);
	}

	// 读取目标指定逻辑部位计数器完整状态.
	public static CombatCounterState getState(LivingEntity target, ResourceLocation partId, ResourceLocation counterId) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(partId, "partId");
		Objects.requireNonNull(counterId, "counterId");
		CombatCounterDefinition definition = CombatCounterRuntime.requireDefinition(counterId);
		validateScope(definition, partId);
		if (target.level().isClientSide()) {
			return CombatCounterClientCache.stateOrDefault(target.getId(), definition, partId, counterId);
		}
		return CombatCounterRuntime.stateOf(target, partId, counterId);
	}

	// 返回目标全部活跃计数器状态的不可变快照（服务端读权威账本, 客户端读同步缓存）.
	public static List<CombatCounterState> getAllStates(LivingEntity target) {
		Objects.requireNonNull(target, "target");
		if (target.level().isClientSide()) {
			return CombatCounterClientCache.snapshot(target.getId());
		}
		return CombatCounterRuntime.snapshotWithThresholds(target);
	}

	// 返回实体级计数器指定档位的有效阈值.
	public static float getEffectiveThreshold(LivingEntity target, ResourceLocation counterId, int thresholdIndex) {
		return thresholdOf(getState(target, counterId), thresholdIndex);
	}

	// 返回部位级计数器指定档位的有效阈值.
	public static float getEffectiveThreshold(LivingEntity target, ResourceLocation partId, ResourceLocation counterId, int thresholdIndex) {
		return thresholdOf(getState(target, partId, counterId), thresholdIndex);
	}

	// 返回实体级计数器当前抗性层数.
	public static int getResistanceLayers(LivingEntity target, ResourceLocation counterId) {
		return getState(target, counterId).resistanceLayers();
	}

	// 返回部位级计数器当前抗性层数.
	public static int getResistanceLayers(LivingEntity target, ResourceLocation partId, ResourceLocation counterId) {
		return getState(target, partId, counterId).resistanceLayers();
	}

	// 返回实体级计数器剩余衰减延迟 tick.
	public static int getDecayDelayRemaining(LivingEntity target, ResourceLocation counterId) {
		return getState(target, counterId).decayDelayRemaining();
	}

	// 返回部位级计数器剩余衰减延迟 tick.
	public static int getDecayDelayRemaining(LivingEntity target, ResourceLocation partId, ResourceLocation counterId) {
		return getState(target, partId, counterId).decayDelayRemaining();
	}

	// 判断实体级计数器当前是否正在衰减.
	public static boolean isDecaying(LivingEntity target, ResourceLocation counterId) {
		CombatCounterDefinition definition = CombatCounterRuntime.requireDefinition(counterId);
		return isDecaying(getState(target, counterId), definition);
	}

	// 判断部位级计数器当前是否正在衰减.
	public static boolean isDecaying(LivingEntity target, ResourceLocation partId, ResourceLocation counterId) {
		CombatCounterDefinition definition = CombatCounterRuntime.requireDefinition(counterId);
		return isDecaying(getState(target, partId, counterId), definition);
	}

	// 直接增加实体级计数器并返回处理后的当前值.
	public static float add(LivingEntity target, ResourceLocation counterId, float amount) {
		return add(target, counterId, amount, CombatCounterRuntime.apiSource());
	}

	// 以指定来源直接增加实体级计数器并返回当前值.
	public static float add(LivingEntity target, ResourceLocation counterId, float amount, ResourceLocation sourceId) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(counterId, "counterId");
		Objects.requireNonNull(sourceId, "sourceId");
		requireServer(target);
		CombatCounterDefinition definition = CombatCounterRuntime.requireDefinition(counterId);
		validateScope(definition, null);
		return applyAdded(target, null, counterId, amount, sourceId);
	}

	// 直接增加指定部位计数器并返回处理后的当前值.
	public static float add(LivingEntity target, ResourceLocation partId, ResourceLocation counterId, float amount) {
		return add(target, partId, counterId, amount, CombatCounterRuntime.apiSource());
	}

	// 以指定来源直接增加部位计数器并返回当前值.
	public static float add(LivingEntity target, ResourceLocation partId, ResourceLocation counterId, float amount, ResourceLocation sourceId) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(partId, "partId");
		Objects.requireNonNull(counterId, "counterId");
		Objects.requireNonNull(sourceId, "sourceId");
		requireServer(target);
		CombatCounterDefinition definition = CombatCounterRuntime.requireDefinition(counterId);
		validateScope(definition, partId);
		return applyAdded(target, partId, counterId, amount, sourceId);
	}

	private static float applyAdded(LivingEntity target, @Nullable ResourceLocation partId, ResourceLocation counterId, float amount, ResourceLocation sourceId) {
		CombatCounterEngine.ApplyResult result = CombatCounterRuntime.applyDirect(target, partId, counterId, amount, sourceId).orElse(null);
		if (result == null) {
			if (partId == null) {
				return getState(target, counterId).value();
			}
			return getState(target, partId, counterId).value();
		}
		return result.valueAfter();
	}

	// 直接设置实体级计数器当前值而不触发阈值.
	public static void setValue(LivingEntity target, ResourceLocation counterId, float value) {
		setValue(target, null, counterId, value);
	}

	// 直接设置部位级计数器当前值而不触发阈值.
	public static void setValue(LivingEntity target, @Nullable ResourceLocation partId, ResourceLocation counterId, float value) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(counterId, "counterId");
		requireServer(target);
		CombatCounterDefinition definition = CombatCounterRuntime.requireDefinition(counterId);
		validateScope(definition, partId);
		CombatCounterRuntime.setValue(target, partId, counterId, value);
	}

	// 重置实体级计数器当前值为初始值并保留抗性层数.
	public static void resetValue(LivingEntity target, ResourceLocation counterId) {
		resetValue(target, null, counterId);
	}

	// 重置部位级计数器当前值为初始值并保留抗性层数.
	public static void resetValue(LivingEntity target, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(counterId, "counterId");
		requireServer(target);
		CombatCounterDefinition definition = CombatCounterRuntime.requireDefinition(counterId);
		validateScope(definition, partId);
		CombatCounterRuntime.resetValue(target, partId, counterId);
	}

	// 重置实体级计数器抗性层数并保留当前值.
	public static void resetResistance(LivingEntity target, ResourceLocation counterId) {
		resetResistance(target, null, counterId);
	}

	// 重置部位级计数器抗性层数并保留当前值.
	public static void resetResistance(LivingEntity target, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(counterId, "counterId");
		requireServer(target);
		CombatCounterDefinition definition = CombatCounterRuntime.requireDefinition(counterId);
		validateScope(definition, partId);
		CombatCounterRuntime.resetResistance(target, partId, counterId);
	}

	// 清除实体级计数器全部状态.
	public static boolean clearCounter(LivingEntity target, ResourceLocation counterId) {
		return clearCounter(target, null, counterId);
	}

	// 清除部位级计数器全部状态.
	public static boolean clearCounter(LivingEntity target, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(counterId, "counterId");
		requireServer(target);
		CombatCounterDefinition definition = CombatCounterRuntime.requireDefinition(counterId);
		validateScope(definition, partId);
		return CombatCounterRuntime.clearCounter(target, partId, counterId);
	}

	// 清除指定部位的全部计数器.
	public static int clearPart(LivingEntity target, ResourceLocation partId) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(partId, "partId");
		requireServer(target);
		return CombatCounterRuntime.clearPart(target, partId);
	}

	// 清除目标全部实体级与部位级计数器.
	public static int clearAll(LivingEntity target) {
		Objects.requireNonNull(target, "target");
		requireServer(target);
		return CombatCounterRuntime.clearAll(target);
	}

	private static float thresholdOf(CombatCounterState state, int thresholdIndex) {
		if (thresholdIndex < 0 || thresholdIndex >= state.effectiveThresholds().size()) {
			throw new IllegalArgumentException("Threshold index " + thresholdIndex + " out of range for " + state.counterId());
		}
		return state.effectiveThresholds().get(thresholdIndex);
	}

	private static boolean isDecaying(CombatCounterState state, CombatCounterDefinition definition) {
		return definition.decayPerTick() > 0.0F && state.value() > 0.0F && state.decayDelayRemaining() == 0;
	}

	private static void validateScope(CombatCounterDefinition definition, @Nullable ResourceLocation partId) {
		if (definition.scope() == CounterScope.ENTITY && partId != null) {
			throw new IllegalArgumentException("Entity-scoped counter must not use partId");
		}
		if (definition.scope() == CounterScope.PART && partId == null) {
			throw new IllegalArgumentException("Part-scoped counter requires partId");
		}
	}

	private static void requireServer(LivingEntity target) {
		if (target.level().isClientSide()) {
			throw new IllegalStateException("Combat counters are server-authoritative; mutations are not allowed on the client");
		}
	}
}