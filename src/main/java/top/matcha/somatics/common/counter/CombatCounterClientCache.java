package top.matcha.somatics.common.counter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.counter.CombatCounterDefinition;
import top.matcha.somatics.api.counter.CombatCounterState;
import top.matcha.somatics.api.counter.CounterScope;
import top.matcha.somatics.api.counter.ThresholdRule;

public class CombatCounterClientCache {
	private static final Map<Integer, LinkedHashMap<String, CombatCounterState>> ENTRIES = new HashMap<>();

	private CombatCounterClientCache() {
	}

	// 用服务端完整快照替换指定实体的客户端计数器缓存.
	public static synchronized void replace(int entityId, List<CombatCounterState> states) {
		Objects.requireNonNull(states, "states");
		if (states.isEmpty()) {
			ENTRIES.remove(entityId);
			return;
		}
		LinkedHashMap<String, CombatCounterState> copy = new LinkedHashMap<>();
		for (CombatCounterState state : states) {
			Objects.requireNonNull(state, "state");
			copy.put(key(state.scope(), state.partId(), state.counterId()), state);
		}
		ENTRIES.put(entityId, copy);
	}

	// 查询客户端实体指定计数器的同步状态.
	public static synchronized Optional<CombatCounterState> find(int entityId, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		Objects.requireNonNull(counterId, "counterId");
		LinkedHashMap<String, CombatCounterState> entries = ENTRIES.get(entityId);
		if (entries == null) {
			return Optional.empty();
		}
		CounterScope scope = partId == null ? CounterScope.ENTITY : CounterScope.PART;
		return Optional.ofNullable(entries.get(key(scope, partId, counterId)));
	}

	// 读取缓存条目, 缺失时按定义返回初始默认状态.
	public static synchronized CombatCounterState stateOrDefault(int entityId, CombatCounterDefinition definition, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		Optional<CombatCounterState> existing = find(entityId, definition.scope() == CounterScope.PART ? partId : null, counterId);
		if (existing.isPresent()) {
			return existing.get();
		}
		List<Float> thresholds = new ArrayList<>(definition.thresholds().size());
		for (ThresholdRule rule : definition.thresholds()) {
			thresholds.add(CombatCounterEngine.effectiveThreshold(counterId, rule, 0, List.of()));
		}
		return new CombatCounterState(definition.scope(), definition.scope() == CounterScope.PART ? partId : null, counterId, definition.initialValue(), 0, definition.decayDelayTicks(), thresholds);
	}

	// 返回指定客户端实体的不可变有序计数器快照.
	public static synchronized List<CombatCounterState> snapshot(int entityId) {
		LinkedHashMap<String, CombatCounterState> entries = ENTRIES.get(entityId);
		if (entries == null || entries.isEmpty()) {
			return List.of();
		}
		return List.copyOf(entries.values());
	}

	// 返回当前存在计数器缓存的客户端实体 id 集合.
	public static synchronized Set<Integer> trackedEntityIds() {
		if (ENTRIES.isEmpty()) {
			return Set.of();
		}
		return Set.copyOf(ENTRIES.keySet());
	}

	// 清除指定客户端实体的计数器缓存.
	public static synchronized void removeEntity(int entityId) {
		ENTRIES.remove(entityId);
	}

	// 客户端每 tick 末按定义本地推算衰减显示.
	public static synchronized void tickCountdown() {
		Iterator<Map.Entry<Integer, LinkedHashMap<String, CombatCounterState>>> targetIterator = ENTRIES.entrySet().iterator();
		while (targetIterator.hasNext()) {
			Map.Entry<Integer, LinkedHashMap<String, CombatCounterState>> target = targetIterator.next();
			Iterator<Map.Entry<String, CombatCounterState>> entryIterator = target.getValue().entrySet().iterator();
			while (entryIterator.hasNext()) {
				Map.Entry<String, CombatCounterState> entry = entryIterator.next();
				CombatCounterState state = entry.getValue();
				CombatCounterDefinition definition = top.matcha.somatics.api.counter.CombatCounterRegistry.get(state.counterId()).orElse(null);
				if (definition == null) {
					continue;
				}
				float value = state.value();
				int delay = state.decayDelayRemaining();
				if (definition.decayPerTick() > 0.0F) {
					if (delay > 0) {
						delay--;
					} else if (value > 0.0F) {
						value = Math.max(0.0F, value - definition.decayPerTick());
					}
				}
				if (value == 0.0F && state.resistanceLayers() == 0 && definition.initialValue() == 0.0F) {
					entryIterator.remove();
					continue;
				}
				if (value != state.value() || delay != state.decayDelayRemaining()) {
					entry.setValue(new CombatCounterState(state.scope(), state.partId(), state.counterId(), value, state.resistanceLayers(), delay, state.effectiveThresholds()));
				}
			}
			if (target.getValue().isEmpty()) {
				targetIterator.remove();
			}
		}
	}

	// 清空全部客户端计数器缓存.
	public static synchronized void clearAll() {
		ENTRIES.clear();
	}

	private static String key(CounterScope scope, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		return scope.name() + "|" + (partId == null ? "" : partId.toString()) + "|" + counterId;
	}
}