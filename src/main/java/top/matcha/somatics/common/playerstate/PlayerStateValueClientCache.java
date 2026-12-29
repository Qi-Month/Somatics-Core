package top.matcha.somatics.common.playerstate;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.playerstate.PlayerStateValueSnapshot;

public class PlayerStateValueClientCache {
	private static final Map<Integer, Map<ResourceLocation, PlayerStateValueSnapshot>> SNAPSHOTS = new HashMap<>();

	private PlayerStateValueClientCache() {
	}

	// 用服务端完整快照替换客户端指定实体的状态值缓存.
	public static synchronized void replace(int entityId, CompoundTag data) {
		Map<ResourceLocation, PlayerStateValueSnapshot> decoded = PlayerStateValueNbt.readSnapshots(data);
		if (decoded.isEmpty()) {
			SNAPSHOTS.remove(entityId);
			return;
		}
		SNAPSHOTS.put(entityId, new LinkedHashMap<>(decoded));
	}

	// 读取客户端指定实体的状态值快照.
	public static synchronized Optional<PlayerStateValueSnapshot> get(int entityId, ResourceLocation valueId) {
		Objects.requireNonNull(valueId, "valueId");
		Map<ResourceLocation, PlayerStateValueSnapshot> snapshots = SNAPSHOTS.get(entityId);
		if (snapshots == null) {
			return Optional.empty();
		}
		return Optional.ofNullable(snapshots.get(valueId));
	}

	// 返回客户端指定实体的全部状态值快照.
	public static synchronized Map<ResourceLocation, PlayerStateValueSnapshot> snapshot(int entityId) {
		Map<ResourceLocation, PlayerStateValueSnapshot> snapshots = SNAPSHOTS.get(entityId);
		if (snapshots == null || snapshots.isEmpty()) {
			return Map.of();
		}
		return Collections.unmodifiableMap(new LinkedHashMap<>(snapshots));
	}

	// 清理指定实体的客户端状态值缓存.
	public static synchronized void remove(int entityId) {
		SNAPSHOTS.remove(entityId);
	}

	// 清空全部客户端状态值缓存.
	public static synchronized void clearAll() {
		SNAPSHOTS.clear();
	}
}