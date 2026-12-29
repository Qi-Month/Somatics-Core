package top.matcha.somatics.common.modifier;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierOperation;

import java.util.*;

public class ModifierStore {
	private final Map<UUID, Map<RecordKey, Entry>> targets = new LinkedHashMap<>();

	// 添加或覆盖一条修正器.
	public synchronized boolean add(UUID targetId, ModifierEntry modifier) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(modifier, "modifier");
		Map<RecordKey, Entry> entries = targets.get(targetId);
		if (entries == null) {
			entries = new LinkedHashMap<>();
			targets.put(targetId, entries);
		}
		RecordKey recordKey = new RecordKey(modifier.key(), modifier.sourceId());
		Entry existing = entries.get(recordKey);
		if (existing != null) {
			existing.update(modifier);
			return true;
		}
		entries.put(recordKey, new Entry(modifier));
		return false;
	}

	// 移除指定目标、键与来源的修正器.
	public synchronized boolean remove(UUID targetId, ResourceLocation key, ResourceLocation sourceId) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(key, "key");
		Objects.requireNonNull(sourceId, "sourceId");
		Map<RecordKey, Entry> entries = targets.get(targetId);
		if (entries == null) {
			return false;
		}
		boolean removed = entries.remove(new RecordKey(key, sourceId)) != null;
		if (entries.isEmpty()) {
			targets.remove(targetId);
		}
		return removed;
	}

	// 返回目标全部修正器的不可变快照（注册先后）.
	public synchronized List<ModifierEntry> getModifiers(UUID targetId) {
		Objects.requireNonNull(targetId, "targetId");
		Map<RecordKey, Entry> entries = targets.get(targetId);
		if (entries == null) {
			return List.of();
		}
		List<ModifierEntry> snapshot = new ArrayList<>(entries.size());
		for (Entry entry : entries.values()) {
			snapshot.add(entry.snapshot());
		}
		return List.copyOf(snapshot);
	}

	// 返回目标在指定键下的修正器不可变快照（注册先后）.
	public synchronized List<ModifierEntry> getModifiers(UUID targetId, ResourceLocation key) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(key, "key");
		Map<RecordKey, Entry> entries = targets.get(targetId);
		if (entries == null) {
			return List.of();
		}
		List<ModifierEntry> snapshot = new ArrayList<>();
		for (Entry entry : entries.values()) {
			if (entry.key.equals(key)) {
				snapshot.add(entry.snapshot());
			}
		}
		return List.copyOf(snapshot);
	}

	// 服务端 tick 末推进全部到期计时，并返回发生变化的实体.
	public synchronized TickOutcome tickOutcome() {
		List<UUID> changed = new ArrayList<>();
		List<UUID> removed = new ArrayList<>();
		Iterator<Map.Entry<UUID, Map<RecordKey, Entry>>> targetIterator = targets.entrySet().iterator();
		while (targetIterator.hasNext()) {
			Map.Entry<UUID, Map<RecordKey, Entry>> targetEntry = targetIterator.next();
			Map<RecordKey, Entry> entries = targetEntry.getValue();
			boolean targetChanged = false;
			Iterator<Entry> entryIterator = entries.values().iterator();
			while (entryIterator.hasNext()) {
				Entry entry = entryIterator.next();
				if (entry.remainingTicks < 0) {
					continue;
				}
				targetChanged = true;
				if (entry.remainingTicks <= 1) {
					entryIterator.remove();
				} else {
					entry.remainingTicks--;
				}
			}
			if (entries.isEmpty()) {
				targetIterator.remove();
				removed.add(targetEntry.getKey());
				changed.add(targetEntry.getKey());
			} else if (targetChanged) {
				changed.add(targetEntry.getKey());
			}
		}
		return new TickOutcome(changed, removed);
	}

	// 服务端 tick 末推进全部到期计时.
	public synchronized void tick() {
		tickOutcome();
	}

	// 移除指定目标上某个来源的全部键修正器.
	public synchronized int removeBySource(UUID targetId, ResourceLocation sourceId) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(sourceId, "sourceId");
		Map<RecordKey, Entry> entries = targets.get(targetId);
		if (entries == null) {
			return 0;
		}
		int removed = 0;
		Iterator<Map.Entry<RecordKey, Entry>> iterator = entries.entrySet().iterator();
		while (iterator.hasNext()) {
			if (iterator.next().getValue().sourceId.equals(sourceId)) {
				iterator.remove();
				removed++;
			}
		}
		if (entries.isEmpty()) {
			targets.remove(targetId);
		}
		return removed;
	}

	// 清除指定目标的全部修正器.
	public synchronized void clearTarget(UUID targetId) {
		Objects.requireNonNull(targetId, "targetId");
		targets.remove(targetId);
	}

	// 清除全部目标的修正器.
	public synchronized void clearAll() {
		targets.clear();
	}

	@Getter
	@Accessors(fluent = true)
	public static class TickOutcome {
		private final List<UUID> changedTargets;
		private final List<UUID> removedTargets;

		// tick 结果记录发生变化的实体与全部清空的实体.
		public TickOutcome(List<UUID> changedTargets, List<UUID> removedTargets) {
			this.changedTargets = List.copyOf(changedTargets);
			this.removedTargets = List.copyOf(removedTargets);
		}
	}

	@Getter
	@Accessors(fluent = true)
	@EqualsAndHashCode
	@ToString
	private static class RecordKey {
		private final ResourceLocation key;
		private final ResourceLocation sourceId;

		private RecordKey(ResourceLocation key, ResourceLocation sourceId) {
			this.key = key;
			this.sourceId = sourceId;
		}
	}

	private static class Entry {

		private final ResourceLocation sourceId;
		private final ResourceLocation key;
		private ModifierOperation operation;
		private double value;
		private int priority;
		private int remainingTicks;

		private Entry(ModifierEntry modifier) {
			sourceId = modifier.sourceId();
			key = modifier.key();
			operation = modifier.operation();
			value = modifier.value();
			priority = modifier.priority();
			remainingTicks = modifier.durationTicks();
		}

		private void update(ModifierEntry modifier) {
			operation = modifier.operation();
			value = modifier.value();
			priority = modifier.priority();
			remainingTicks = modifier.durationTicks();
		}

		private ModifierEntry snapshot() {
			return new ModifierEntry(sourceId, key, operation, value, priority, remainingTicks);
		}
	}
}