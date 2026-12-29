package top.matcha.somatics.common.counter;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.counter.CombatCounterState;
import top.matcha.somatics.api.counter.CounterScope;

public class CombatCounterNbt {
	public static final int DATA_VERSION = 1;
	private static final String KEY_VERSION = "version";
	private static final String KEY_ENTRIES = "entries";
	private static final String KEY_SCOPE = "scope";
	private static final String KEY_PART = "part";
	private static final String KEY_ID = "id";
	private static final String KEY_VALUE = "value";
	private static final String KEY_LAYERS = "resistanceLayers";
	private static final String KEY_DELAY = "decayDelayRemaining";

	private CombatCounterNbt() {
	}

	// 把计数器状态列表编码为版本化 NBT.
	public static CompoundTag write(List<CombatCounterState> states) {
		Objects.requireNonNull(states, "states");
		CompoundTag root = new CompoundTag();
		root.putInt(KEY_VERSION, DATA_VERSION);
		ListTag list = new ListTag();
		for (CombatCounterState state : states) {
			Objects.requireNonNull(state, "state");
			CompoundTag entry = new CompoundTag();
			entry.putString(KEY_SCOPE, state.scope().name());
			if (state.scope() == CounterScope.PART) {
				entry.putString(KEY_PART, Objects.requireNonNull(state.partId(), "partId").toString());
			}
			entry.putString(KEY_ID, state.counterId().toString());
			entry.putFloat(KEY_VALUE, state.value());
			entry.putInt(KEY_LAYERS, state.resistanceLayers());
			entry.putInt(KEY_DELAY, state.decayDelayRemaining());
			list.add(entry);
		}
		root.put(KEY_ENTRIES, list);
		return root;
	}

	// 从版本化 NBT 解码计数器状态列表, 非法条目静默跳过.
	public static List<CombatCounterState> read(CompoundTag root) {
		if (root == null || !root.contains(KEY_VERSION, Tag.TAG_INT) || root.getInt(KEY_VERSION) != DATA_VERSION || !root.contains(KEY_ENTRIES, Tag.TAG_LIST)) {
			return List.of();
		}
		ListTag list = root.getList(KEY_ENTRIES, Tag.TAG_COMPOUND);
		if (list.isEmpty()) {
			return List.of();
		}
		List<CombatCounterState> states = new ArrayList<>();
		Set<String> seen = new LinkedHashSet<>();
		for (int index = 0; index < list.size(); index++) {
			CompoundTag entry = list.getCompound(index);
			if (!entry.contains(KEY_SCOPE, Tag.TAG_STRING) || !entry.contains(KEY_ID, Tag.TAG_STRING) || !entry.contains(KEY_VALUE, Tag.TAG_FLOAT) || !entry.contains(KEY_LAYERS, Tag.TAG_INT) || !entry.contains(KEY_DELAY, Tag.TAG_INT)) {
				continue;
			}
			CounterScope scope;
			try {
				scope = CounterScope.valueOf(entry.getString(KEY_SCOPE));
			} catch (IllegalArgumentException exception) {
				continue;
			}
			ResourceLocation counterId = ResourceLocation.tryParse(entry.getString(KEY_ID));
			if (counterId == null) {
				continue;
			}
			ResourceLocation partId = null;
			if (scope == CounterScope.PART) {
				if (!entry.contains(KEY_PART, Tag.TAG_STRING)) {
					continue;
				}
				partId = ResourceLocation.tryParse(entry.getString(KEY_PART));
				if (partId == null) {
					continue;
				}
			}
			float value = entry.getFloat(KEY_VALUE);
			int layers = entry.getInt(KEY_LAYERS);
			int delay = entry.getInt(KEY_DELAY);
			if (!Float.isFinite(value) || value < 0.0F || layers < 0 || delay < 0) {
				continue;
			}
			String key = scope.name() + "|" + (partId == null ? "" : partId.toString()) + "|" + counterId;
			if (!seen.add(key)) {
				continue;
			}
			try {
				states.add(new CombatCounterState(scope, partId, counterId, value, layers, delay));
			} catch (IllegalArgumentException exception) {
				seen.remove(key);
			}
		}
		if (states.isEmpty()) {
			return List.of();
		}
		return List.copyOf(states);
	}
}