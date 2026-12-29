package top.matcha.somatics.common.state;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

public class EntityStateNbt {

	public static final int DATA_VERSION = 1;
	private static final String KEY_VERSION = "version";
	private static final String KEY_STATES = "states";
	private static final String KEY_ID = "id";
	private static final String KEY_REMAINING = "remainingTicks";

	private EntityStateNbt() {
	}

	// 把有序状态表编码为 NBT.
	public static CompoundTag write(Map<ResourceLocation, Integer> states) {
		Objects.requireNonNull(states, "states");
		CompoundTag root = new CompoundTag();
		root.putInt(KEY_VERSION, DATA_VERSION);
		ListTag list = new ListTag();
		for (Map.Entry<ResourceLocation, Integer> state : states.entrySet()) {
			Objects.requireNonNull(state.getKey(), "state id");
			Objects.requireNonNull(state.getValue(), "remainingTicks");
			if (state.getValue() < -1) {
				throw new IllegalArgumentException("remainingTicks must be -1 or >= 0, got " + state.getValue());
			}
			CompoundTag entry = new CompoundTag();
			entry.putString(KEY_ID, state.getKey().toString());
			entry.putInt(KEY_REMAINING, state.getValue());
			list.add(entry);
		}
		root.put(KEY_STATES, list);
		return root;
	}

	// 从 NBT 解码状态表；非法内容被静默忽略, 不抛出.
	public static Map<ResourceLocation, Integer> read(CompoundTag root) {
		if (root == null || !root.contains(KEY_VERSION, Tag.TAG_INT)
				|| root.getInt(KEY_VERSION) != DATA_VERSION
				|| !root.contains(KEY_STATES, Tag.TAG_LIST)) {
			return Map.of();
		}
		ListTag list = root.getList(KEY_STATES, Tag.TAG_COMPOUND);
		if (list.isEmpty()) {
			return Map.of();
		}
		LinkedHashMap<ResourceLocation, Integer> states = new LinkedHashMap<>();
		for (int index = 0; index < list.size(); index++) {
			CompoundTag entry = list.getCompound(index);
			if (!entry.contains(KEY_ID, Tag.TAG_STRING) || !entry.contains(KEY_REMAINING, Tag.TAG_INT)) {
				continue;
			}
			ResourceLocation id = ResourceLocation.tryParse(entry.getString(KEY_ID));
			int remainingTicks = entry.getInt(KEY_REMAINING);
			if (id == null || remainingTicks < -1 || states.containsKey(id)) {
				continue;
			}
			states.put(id, remainingTicks);
		}
		return states.isEmpty() ? Map.of() : Collections.unmodifiableMap(states);
	}
}