package top.matcha.somatics.common.playerstate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.playerstate.PlayerStateValueSnapshot;

public class PlayerStateValueNbt {
	public static final int VERSION = 1;

	private PlayerStateValueNbt() {
	}

	// 将持久化状态值映射写为版本化 NBT 标签.
	public static CompoundTag writeValues(Map<ResourceLocation, Integer> values) {
		CompoundTag root = new CompoundTag();
		root.putInt("version", VERSION);
		ListTag list = new ListTag();
		for (Map.Entry<ResourceLocation, Integer> entry : values.entrySet()) {
			if (entry.getKey() == null || entry.getValue() == null || entry.getValue() < 0) {
				continue;
			}
			CompoundTag item = new CompoundTag();
			item.putString("id", entry.getKey().toString());
			item.putInt("value", entry.getValue());
			list.add(item);
		}
		root.put("values", list);
		return root;
	}

	// 从版本化 NBT 读取持久化状态值，过滤非法与重复条目.
	public static Map<ResourceLocation, Integer> readValues(CompoundTag root) {
		if (root == null || !root.contains("version", Tag.TAG_INT) || root.getInt("version") != VERSION) {
			return Map.of();
		}
		ListTag list = root.getList("values", Tag.TAG_COMPOUND);
		Map<ResourceLocation, Integer> values = new LinkedHashMap<>();
		for (int index = 0; index < list.size(); index++) {
			CompoundTag item = list.getCompound(index);
			ResourceLocation id = ResourceLocation.tryParse(item.getString("id"));
			if (id == null || values.containsKey(id) || !item.contains("value", Tag.TAG_INT)) {
				continue;
			}
			int value = item.getInt("value");
			if (value < 0) {
				continue;
			}
			values.put(id, value);
		}
		return Collections.unmodifiableMap(values);
	}

	// 将客户端同步快照写为版本化 NBT 标签.
	public static CompoundTag writeSnapshots(Map<ResourceLocation, PlayerStateValueSnapshot> snapshots) {
		CompoundTag root = new CompoundTag();
		root.putInt("version", VERSION);
		ListTag list = new ListTag();
		for (PlayerStateValueSnapshot snapshot : snapshots.values()) {
			if (snapshot == null || snapshot.value() < 0 || snapshot.effectiveMax() < 0
					|| snapshot.value() > snapshot.effectiveMax()) {
				continue;
			}
			CompoundTag item = new CompoundTag();
			item.putString("id", snapshot.valueId().toString());
			item.putInt("value", snapshot.value());
			item.putInt("max", snapshot.effectiveMax());
			list.add(item);
		}
		root.put("snapshots", list);
		return root;
	}

	// 从网络快照标签读取玩家状态值快照，过滤非法与重复条目.
	public static Map<ResourceLocation, PlayerStateValueSnapshot> readSnapshots(CompoundTag root) {
		if (root == null || !root.contains("version", Tag.TAG_INT) || root.getInt("version") != VERSION) {
			return Map.of();
		}
		ListTag list = root.getList("snapshots", Tag.TAG_COMPOUND);
		Map<ResourceLocation, PlayerStateValueSnapshot> snapshots = new LinkedHashMap<>();
		for (int index = 0; index < list.size(); index++) {
			CompoundTag item = list.getCompound(index);
			ResourceLocation id = ResourceLocation.tryParse(item.getString("id"));
			if (id == null || snapshots.containsKey(id) || !item.contains("value", Tag.TAG_INT)
					|| !item.contains("max", Tag.TAG_INT)) {
				continue;
			}
			int value = item.getInt("value");
			int max = item.getInt("max");
			if (value < 0 || max < 0 || value > max) {
				continue;
			}
			snapshots.put(id, new PlayerStateValueSnapshot(id, value, max));
		}
		return Collections.unmodifiableMap(snapshots);
	}
}