package top.matcha.somatics.common.modifier;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierOperation;

public class ModifierNbt {
	public static final int VERSION = 1;
	public static final String VERSION_KEY = "version";
	public static final String DEFENSE_KEY = "defense";
	public static final String DAMAGE_KEY = "damage";

	// 禁止实例化修正器编解码工具.
	private ModifierNbt() {
	}

	// 将防御与受伤修正器列表编码为带版本号的复合标签.
	public static CompoundTag write(List<ModifierEntry> defense, List<ModifierEntry> damage) {
		CompoundTag root = new CompoundTag();
		root.putInt(VERSION_KEY, VERSION);
		root.put(DEFENSE_KEY, writeList(defense));
		root.put(DAMAGE_KEY, writeList(damage));
		return root;
	}

	// 从复合标签读取防御修正器列表，格式非法时返回空表.
	public static List<ModifierEntry> readDefense(CompoundTag root) {
		return readList(root, DEFENSE_KEY);
	}

	// 从复合标签读取受伤修正器列表，格式非法时返回空表.
	public static List<ModifierEntry> readDamage(CompoundTag root) {
		return readList(root, DAMAGE_KEY);
	}

	private static ListTag writeList(List<ModifierEntry> entries) {
		ListTag list = new ListTag();
		for (ModifierEntry entry : entries) {
			CompoundTag tag = new CompoundTag();
			tag.putString("sourceId", entry.sourceId().toString());
			tag.putString("key", entry.key().toString());
			tag.putString("operation", entry.operation().name());
			tag.putDouble("value", entry.value());
			tag.putInt("priority", entry.priority());
			tag.putInt("durationTicks", entry.durationTicks());
			list.add(tag);
		}
		return list;
	}

	private static List<ModifierEntry> readList(CompoundTag root, String key) {
		if (root == null || !root.contains(VERSION_KEY, Tag.TAG_INT) || root.getInt(VERSION_KEY) != VERSION) {
			return List.of();
		}
		ListTag list = root.getList(key, Tag.TAG_COMPOUND);
		List<ModifierEntry> entries = new ArrayList<>(list.size());
		for (int index = 0; index < list.size(); index++) {
			CompoundTag tag = list.getCompound(index);
			String rawSource = tag.getString("sourceId");
			String rawKey = tag.getString("key");
			ResourceLocation sourceId = ResourceLocation.tryParse(rawSource);
			ResourceLocation statKey = ResourceLocation.tryParse(rawKey);
			if (sourceId == null || statKey == null) {
				continue;
			}
			ModifierOperation operation;
			try {
				operation = ModifierOperation.valueOf(tag.getString("operation"));
			} catch (IllegalArgumentException exception) {
				continue;
			}
			double value = tag.getDouble("value");
			int priority = tag.getInt("priority");
			int duration = tag.getInt("durationTicks");
			if (!Double.isFinite(value) || duration < -1) {
				continue;
			}
			try {
				entries.add(new ModifierEntry(sourceId, statKey, operation, value, priority, duration));
			} catch (IllegalArgumentException exception) {
				continue;
			}
		}
		return List.copyOf(entries);
	}
}