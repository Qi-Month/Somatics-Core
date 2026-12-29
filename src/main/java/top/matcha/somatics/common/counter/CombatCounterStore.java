package top.matcha.somatics.common.counter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.Getter;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.counter.CombatCounterDefinition;
import top.matcha.somatics.api.counter.CombatCounterState;
import top.matcha.somatics.api.counter.CounterScope;

public class CombatCounterStore {
	private final Map<UUID, LinkedHashMap<ResourceLocation, Entry>> entityEntries = new LinkedHashMap<>();
	private final Map<UUID, LinkedHashMap<ResourceLocation, LinkedHashMap<ResourceLocation, Entry>>> partEntries = new LinkedHashMap<>();

	// 读取目标指定作用域计数器的当前快照.
	public synchronized Optional<CombatCounterState> get(UUID targetId, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(counterId, "counterId");
		Entry entry = findEntry(targetId, partId, counterId);
		if (entry == null) {
			return Optional.empty();
		}
		CounterScope scope = partId == null ? CounterScope.ENTITY : CounterScope.PART;
		return Optional.of(new CombatCounterState(scope, partId, counterId, entry.value, entry.resistanceLayers, entry.decayDelayRemaining));
	}

	// 返回目标全部计数器的不可变有序快照, 实体级在前部位级在后.
	public synchronized List<CombatCounterState> snapshot(UUID targetId) {
		Objects.requireNonNull(targetId, "targetId");
		List<CombatCounterState> states = new ArrayList<>();
		LinkedHashMap<ResourceLocation, Entry> entities = entityEntries.get(targetId);
		if (entities != null) {
			for (Map.Entry<ResourceLocation, Entry> entry : entities.entrySet()) {
				states.add(toState(CounterScope.ENTITY, null, entry.getKey(), entry.getValue()));
			}
		}
		LinkedHashMap<ResourceLocation, LinkedHashMap<ResourceLocation, Entry>> parts = partEntries.get(targetId);
		if (parts != null) {
			for (Map.Entry<ResourceLocation, LinkedHashMap<ResourceLocation, Entry>> part : parts.entrySet()) {
				for (Map.Entry<ResourceLocation, Entry> entry : part.getValue().entrySet()) {
					states.add(toState(CounterScope.PART, part.getKey(), entry.getKey(), entry.getValue()));
				}
			}
		}
		if (states.isEmpty()) {
			return List.of();
		}
		return List.copyOf(states);
	}

	// 判断目标是否存在任意计数器条目.
	public synchronized boolean hasAny(UUID targetId) {
		Objects.requireNonNull(targetId, "targetId");
		LinkedHashMap<ResourceLocation, Entry> entities = entityEntries.get(targetId);
		LinkedHashMap<ResourceLocation, LinkedHashMap<ResourceLocation, Entry>> parts = partEntries.get(targetId);
		return (entities != null && !entities.isEmpty()) || (parts != null && !parts.isEmpty());
	}

	// 写入或替换一条计数器条目, 默认状态条目直接移除.
	public synchronized void put(UUID targetId, @Nullable ResourceLocation partId, ResourceLocation counterId, float value, int resistanceLayers, int decayDelayRemaining, CombatCounterDefinition definition) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(counterId, "counterId");
		Objects.requireNonNull(definition, "definition");
		if (value == 0.0F && resistanceLayers == 0 && definition.initialValue() == 0.0F) {
			remove(targetId, partId, counterId);
			return;
		}
		Map<ResourceLocation, Entry> entries = entriesForWrite(targetId, partId);
		entries.put(counterId, new Entry(value, resistanceLayers, decayDelayRemaining));
	}

	// 移除一条计数器条目.
	public synchronized boolean remove(UUID targetId, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(counterId, "counterId");
		if (partId == null) {
			LinkedHashMap<ResourceLocation, Entry> entities = entityEntries.get(targetId);
			if (entities == null || entities.remove(counterId) == null) {
				return false;
			}
			if (entities.isEmpty()) {
				entityEntries.remove(targetId);
			}
			return true;
		}
		LinkedHashMap<ResourceLocation, LinkedHashMap<ResourceLocation, Entry>> parts = partEntries.get(targetId);
		if (parts == null) {
			return false;
		}
		LinkedHashMap<ResourceLocation, Entry> entries = parts.get(partId);
		if (entries == null || entries.remove(counterId) == null) {
			return false;
		}
		if (entries.isEmpty()) {
			parts.remove(partId);
		}
		if (parts.isEmpty()) {
			partEntries.remove(targetId);
		}
		return true;
	}

	// 清空指定部位的全部计数器条目, 返回移除数量.
	public synchronized int clearPart(UUID targetId, ResourceLocation partId) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(partId, "partId");
		LinkedHashMap<ResourceLocation, LinkedHashMap<ResourceLocation, Entry>> parts = partEntries.get(targetId);
		if (parts == null) {
			return 0;
		}
		LinkedHashMap<ResourceLocation, Entry> removed = parts.remove(partId);
		if (parts.isEmpty()) {
			partEntries.remove(targetId);
		}
		return removed == null ? 0 : removed.size();
	}

	// 清空目标全部实体级与部位级计数器, 返回移除数量.
	public synchronized int clearTarget(UUID targetId) {
		Objects.requireNonNull(targetId, "targetId");
		int removed = 0;
		LinkedHashMap<ResourceLocation, Entry> entities = entityEntries.remove(targetId);
		if (entities != null) {
			removed += entities.size();
		}
		LinkedHashMap<ResourceLocation, LinkedHashMap<ResourceLocation, Entry>> parts = partEntries.remove(targetId);
		if (parts != null) {
			for (LinkedHashMap<ResourceLocation, Entry> entries : parts.values()) {
				removed += entries.size();
			}
		}
		return removed;
	}

	// 用给定快照整体替换目标账本, 用于读档恢复.
	public synchronized void replaceTarget(UUID targetId, List<CombatCounterState> states) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(states, "states");
		entityEntries.remove(targetId);
		partEntries.remove(targetId);
		for (CombatCounterState state : states) {
			Objects.requireNonNull(state, "state");
			Map<ResourceLocation, Entry> entries = entriesForWrite(targetId, state.scope() == CounterScope.PART ? state.partId() : null);
			entries.put(state.counterId(), new Entry(state.value(), state.resistanceLayers(), state.decayDelayRemaining()));
		}
	}

	// 清空全部目标计数器.
	public synchronized void clearAll() {
		entityEntries.clear();
		partEntries.clear();
	}

	// 推进全部目标的服务端衰减计时, 返回变化与立即同步目标.
	public synchronized TickOutcome tick(Map<ResourceLocation, CombatCounterDefinition> definitions) {
		Objects.requireNonNull(definitions, "definitions");
		Set<UUID> changedTargets = new LinkedHashSet<>();
		Set<UUID> immediateSyncTargets = new LinkedHashSet<>();
		for (Map.Entry<UUID, LinkedHashMap<ResourceLocation, Entry>> target : entityEntries.entrySet()) {
			tickEntries(target.getKey(), target.getValue(), definitions, changedTargets, immediateSyncTargets);
		}
		entityEntries.entrySet().removeIf((entry) -> {
			return entry.getValue().isEmpty();
		});
		for (Map.Entry<UUID, LinkedHashMap<ResourceLocation, LinkedHashMap<ResourceLocation, Entry>>> target : partEntries.entrySet()) {
			for (Map.Entry<ResourceLocation, LinkedHashMap<ResourceLocation, Entry>> part : target.getValue().entrySet()) {
				tickEntries(target.getKey(), part.getValue(), definitions, changedTargets, immediateSyncTargets);
			}
			target.getValue().entrySet().removeIf((entry) -> {
				return entry.getValue().isEmpty();
			});
		}
		partEntries.entrySet().removeIf((entry) -> {
			return entry.getValue().isEmpty();
		});
		return new TickOutcome(new ArrayList<>(changedTargets), new ArrayList<>(immediateSyncTargets));
	}

	private void tickEntries(UUID targetId, LinkedHashMap<ResourceLocation, Entry> entries, Map<ResourceLocation, CombatCounterDefinition> definitions, Set<UUID> changedTargets, Set<UUID> immediateSyncTargets) {
		java.util.Iterator<Map.Entry<ResourceLocation, Entry>> iterator = entries.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<ResourceLocation, Entry> entryView = iterator.next();
			CombatCounterDefinition definition = definitions.get(entryView.getKey());
			if (definition == null) {
				continue;
			}
			Entry entry = entryView.getValue();
			boolean changed = false;
			if (definition.decayPerTick() > 0.0F) {
				if (entry.decayDelayRemaining > 0) {
					entry.decayDelayRemaining--;
					changed = true;
				} else if (entry.value > 0.0F) {
					float next = Math.max(0.0F, entry.value - definition.decayPerTick());
					if (next != entry.value) {
						entry.value = next;
						changed = true;
					}
				}
			}
			if (entry.value == 0.0F && entry.resistanceLayers == 0 && definition.initialValue() == 0.0F) {
				iterator.remove();
				changedTargets.add(targetId);
				immediateSyncTargets.add(targetId);
				continue;
			}
			if (changed) {
				changedTargets.add(targetId);
				if (entry.value == 0.0F) {
					immediateSyncTargets.add(targetId);
				}
			}
		}
	}

	private Entry findEntry(UUID targetId, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		if (partId == null) {
			LinkedHashMap<ResourceLocation, Entry> entries = entityEntries.get(targetId);
			return entries == null ? null : entries.get(counterId);
		}
		LinkedHashMap<ResourceLocation, LinkedHashMap<ResourceLocation, Entry>> parts = partEntries.get(targetId);
		if (parts == null) {
			return null;
		}
		LinkedHashMap<ResourceLocation, Entry> entries = parts.get(partId);
		return entries == null ? null : entries.get(counterId);
	}

	private Map<ResourceLocation, Entry> entriesForWrite(UUID targetId, @Nullable ResourceLocation partId) {
		if (partId == null) {
			return entityEntries.computeIfAbsent(targetId, (key) -> {
				return new LinkedHashMap<>();
			});
		}
		LinkedHashMap<ResourceLocation, LinkedHashMap<ResourceLocation, Entry>> parts = partEntries.computeIfAbsent(targetId, (key) -> {
			return new LinkedHashMap<>();
		});
		return parts.computeIfAbsent(partId, (key) -> {
			return new LinkedHashMap<>();
		});
	}

	private static CombatCounterState toState(CounterScope scope, @Nullable ResourceLocation partId, ResourceLocation counterId, Entry entry) {
		return new CombatCounterState(scope, partId, counterId, entry.value, entry.resistanceLayers, entry.decayDelayRemaining);
	}

	private static class Entry {
		private float value;
		private int resistanceLayers;
		private int decayDelayRemaining;

		private Entry(float value, int resistanceLayers, int decayDelayRemaining) {
			this.value = value;
			this.resistanceLayers = resistanceLayers;
			this.decayDelayRemaining = decayDelayRemaining;
		}
	}

	@Getter
	@Accessors(fluent = true)
	public static class TickOutcome {
		private final List<UUID> changedTargets;
		private final List<UUID> immediateSyncTargets;

		// 保存一次 tick 推进后的持久化与同步目标清单.
		public TickOutcome(List<UUID> changedTargets, List<UUID> immediateSyncTargets) {
			this.changedTargets = List.copyOf(changedTargets);
			this.immediateSyncTargets = List.copyOf(immediateSyncTargets);
		}
	}
}