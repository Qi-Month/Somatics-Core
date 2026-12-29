package top.matcha.somatics.api.damage;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public class DamageDedupeTable {

	private final Set<EntryKey> seen = new LinkedHashSet<>();
	private long tick;
	private boolean hasTick;

	// 推进到指定 gameTime：与上次不同则清空本表.
	public synchronized void beginTick(long gameTime) {
		if (!hasTick || tick != gameTime) {
			seen.clear();
			tick = gameTime;
			hasTick = true;
		}
	}

	// 在指定 tick 下登记一次命中; 已存在相同键返回 false（重复）.
	public synchronized boolean register(long gameTime, Object dedupeKey, UUID targetId, Object scope) {
		Objects.requireNonNull(dedupeKey, "dedupeKey");
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(scope, "scope");
		beginTick(gameTime);
		return seen.add(new EntryKey(dedupeKey, targetId, scope));
	}

	// 清空去重表（服务端 tick 末/停服调用）.
	public synchronized void clear() {
		seen.clear();
		hasTick = false;
	}

	// 当前 tick 已登记条目数.
	public synchronized int size() {
		return seen.size();
	}

	private static class EntryKey {

		private final Object dedupeKey;
		private final UUID targetId;
		private final Object scope;
		private final int hash;

		private EntryKey(Object dedupeKey, UUID targetId, Object scope) {
			this.dedupeKey = dedupeKey;
			this.targetId = targetId;
			this.scope = scope;
			this.hash = 31 * (31 * System.identityHashCode(dedupeKey) + targetId.hashCode()) + scope.hashCode();
		}

		@Override
		public boolean equals(Object other) {
			if (this == other) {
				return true;
			}
			if (!(other instanceof EntryKey)) {
				return false;
			}
			EntryKey key = (EntryKey) other;
			return dedupeKey == key.dedupeKey && targetId.equals(key.targetId) && scope.equals(key.scope);
		}

		@Override
		public int hashCode() {
			return hash;
		}
	}
}