package top.matcha.somatics.common.state;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/**
 * 实体状态持久化数据的 NBT 编解码（宿主 PersistentData 中 somatics_core:entity_states 条目的内容）.
 *
 * <p>结构：{@code {version:1, states:[{id:"namespace:path", remainingTicks:int}, ...]}}.
 * 读取时对非法/缺失字段、错误版本、重复 id 与小于 -1 的时长做容错过滤；未知状态 id 的过滤由运行期根据注册表执行.</p>
 */
public final class EntityStateNbt {

    /** 当前持久化结构版本. */
    public static final int DATA_VERSION = 1;
    private static final String KEY_VERSION = "version";
    private static final String KEY_STATES = "states";
    private static final String KEY_ID = "id";
    private static final String KEY_REMAINING = "remainingTicks";

    private EntityStateNbt() {
    }

    /**
     * 把有序状态表编码为 NBT.
     *
     * @param states 状态 id 到剩余时长的有序表, 时长必须为 -1 或非负整数
     * @return 新的根 CompoundTag
     */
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

    /**
     * 从 NBT 解码状态表；非法内容被静默忽略, 不抛出.
     *
     * @param root 根 CompoundTag（可为 null）
     * @return 不可变有序表；根无效时为空 Map
     */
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