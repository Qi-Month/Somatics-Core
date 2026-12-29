package top.matcha.somatics.api.playerstate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;

public class PlayerStateValueStore {
	private final Map<UUID, Map<ResourceLocation, Integer>> players = new LinkedHashMap<>();

	// 初始化玩家尚未记录的状态值，已存在时返回 false.
	public synchronized boolean initialize(UUID playerId, ResourceLocation valueId, int initialValue) {
		Objects.requireNonNull(playerId, "playerId");
		Objects.requireNonNull(valueId, "valueId");
		requireNonNegative(initialValue, "initialValue");
		Map<ResourceLocation, Integer> values = players.computeIfAbsent(playerId, (key) -> {
			return new LinkedHashMap<>();
		});
		if (values.containsKey(valueId)) {
			return false;
		}
		values.put(valueId, initialValue);
		return true;
	}

	// 查询玩家指定状态值的当前已初始化值.
	public synchronized OptionalInt get(UUID playerId, ResourceLocation valueId) {
		Objects.requireNonNull(playerId, "playerId");
		Objects.requireNonNull(valueId, "valueId");
		Map<ResourceLocation, Integer> values = players.get(playerId);
		if (values == null) {
			return OptionalInt.empty();
		}
		Integer value = values.get(valueId);
		if (value == null) {
			return OptionalInt.empty();
		}
		return OptionalInt.of(value);
	}

	// 写入玩家指定状态值并返回旧值.
	public synchronized OptionalInt put(UUID playerId, ResourceLocation valueId, int value) {
		Objects.requireNonNull(playerId, "playerId");
		Objects.requireNonNull(valueId, "valueId");
		requireNonNegative(value, "value");
		Map<ResourceLocation, Integer> values = players.computeIfAbsent(playerId, (key) -> {
			return new LinkedHashMap<>();
		});
		Integer previous = values.put(valueId, value);
		if (previous == null) {
			return OptionalInt.empty();
		}
		return OptionalInt.of(previous);
	}

	// 判断玩家是否已记录指定状态值.
	public synchronized boolean contains(UUID playerId, ResourceLocation valueId) {
		Objects.requireNonNull(playerId, "playerId");
		Objects.requireNonNull(valueId, "valueId");
		Map<ResourceLocation, Integer> values = players.get(playerId);
		return values != null && values.containsKey(valueId);
	}

	// 移除玩家指定状态值并返回是否成功.
	public synchronized boolean remove(UUID playerId, ResourceLocation valueId) {
		Objects.requireNonNull(playerId, "playerId");
		Objects.requireNonNull(valueId, "valueId");
		Map<ResourceLocation, Integer> values = players.get(playerId);
		if (values == null) {
			return false;
		}
		boolean removed = values.remove(valueId) != null;
		if (values.isEmpty()) {
			players.remove(playerId);
		}
		return removed;
	}

	// 返回玩家全部状态值的不可变有序快照.
	public synchronized Map<ResourceLocation, Integer> snapshot(UUID playerId) {
		Objects.requireNonNull(playerId, "playerId");
		Map<ResourceLocation, Integer> values = players.get(playerId);
		if (values == null || values.isEmpty()) {
			return Map.of();
		}
		return Collections.unmodifiableMap(new LinkedHashMap<>(values));
	}

	// 清除指定玩家的全部状态值.
	public synchronized boolean clearTarget(UUID playerId) {
		Objects.requireNonNull(playerId, "playerId");
		return players.remove(playerId) != null;
	}

	// 清空全部玩家状态值.
	public synchronized void clearAll() {
		players.clear();
	}

	private static void requireNonNegative(int value, String name) {
		if (value < 0) {
			throw new IllegalArgumentException(name + " must be >= 0, got " + value);
		}
	}
}