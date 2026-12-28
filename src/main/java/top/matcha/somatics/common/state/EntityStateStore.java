package top.matcha.somatics.common.state;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.state.EntityStateDefinition;

/**
 * 按实体 UUID 存储活跃状态的纯内存账本, 每个目标内按首次加入顺序排列.
 *
 * <p>本类不依赖 Forge 运行期, 可在纯 JVM 自检中直接驱动；事件发布、运行期实体引用、
 * 持久化与网络同步由 {@link EntityStateRuntime} 负责.</p>
 *
 * <p>刷新只重置剩余时长并保持原顺序；退出后重新加入排到末尾；移除目标的最后一个状态会同时移除目标条目.
 * 每次条目变更都会分配单调递增的内部版本号, 供 tick 事件中判断状态是否被重入修改.</p>
 */
public final class EntityStateStore {

    /** 永久状态的剩余时长. */
    public static final int PERMANENT = -1;

    private final Map<UUID, LinkedHashMap<ResourceLocation, Entry>> targets = new LinkedHashMap<>();
    private long revisionCounter;

    /**
     * 仅在状态不存在时加入一个新状态.
     *
     * @param targetId      目标实体 UUID
     * @param stateId       状态 id
     * @param durationTicks 初始剩余时长（-1 或非负整数）
     * @return 确实新增返回 true；该目标已有该状态时返回 false 且不修改原记录
     */
    public synchronized boolean putNew(UUID targetId, ResourceLocation stateId, int durationTicks) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(stateId, "stateId");
        EntityStateDefinition.validateDuration(durationTicks);
        LinkedHashMap<ResourceLocation, Entry> entries = targets.get(targetId);
        if (entries != null && entries.containsKey(stateId)) {
            return false;
        }
        if (entries == null) {
            entries = new LinkedHashMap<>();
            targets.put(targetId, entries);
        }
        entries.put(stateId, new Entry(durationTicks, nextRevision()));
        return true;
    }

    /**
     * 刷新已存在状态的剩余时长, 保持首次加入顺序不变.
     *
     * @param targetId      目标实体 UUID
     * @param stateId       状态 id
     * @param durationTicks 新的剩余时长（-1 或非负整数）
     * @return 状态存在并已刷新返回 true；不存在返回 false
     */
    public synchronized boolean refresh(UUID targetId, ResourceLocation stateId, int durationTicks) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(stateId, "stateId");
        EntityStateDefinition.validateDuration(durationTicks);
        LinkedHashMap<ResourceLocation, Entry> entries = targets.get(targetId);
        Entry entry = entries == null ? null : entries.get(stateId);
        if (entry == null) {
            return false;
        }
        entry.remainingTicks = durationTicks;
        entry.revision = nextRevision();
        return true;
    }

    /**
     * 查询目标指定状态的剩余时长.
     *
     * @return 不存在为 empty；否则为 -1 或当前剩余 tick 数
     */
    public synchronized OptionalInt getRemaining(UUID targetId, ResourceLocation stateId) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(stateId, "stateId");
        Entry entry = find(targetId, stateId);
        return entry == null ? OptionalInt.empty() : OptionalInt.of(entry.remainingTicks);
    }

    /**
     * 判断目标是否处于指定状态.
     */
    public synchronized boolean contains(UUID targetId, ResourceLocation stateId) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(stateId, "stateId");
        return find(targetId, stateId) != null;
    }

    /**
     * 返回目标全部活跃状态的不可变有序快照.
     */
    public synchronized Map<ResourceLocation, Integer> snapshot(UUID targetId) {
        Objects.requireNonNull(targetId, "targetId");
        LinkedHashMap<ResourceLocation, Entry> entries = targets.get(targetId);
        return entries == null ? Map.of() : snapshot(entries);
    }

    /**
     * 返回全部目标活跃状态的不可变快照（目标按首次出现顺序, 状态按首次加入顺序）.
     */
    public synchronized Map<UUID, Map<ResourceLocation, Integer>> snapshotAll() {
        if (targets.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Map<ResourceLocation, Integer>> snapshot = new LinkedHashMap<>();
        for (Map.Entry<UUID, LinkedHashMap<ResourceLocation, Entry>> target : targets.entrySet()) {
            snapshot.put(target.getKey(), snapshot(target.getValue()));
        }
        return Collections.unmodifiableMap(snapshot);
    }

    /**
     * 移除目标的一个状态.
     *
     * @return 确实移除返回 true；不存在返回 false
     */
    public synchronized boolean remove(UUID targetId, ResourceLocation stateId) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(stateId, "stateId");
        LinkedHashMap<ResourceLocation, Entry> entries = targets.get(targetId);
        if (entries == null || entries.remove(stateId) == null) {
            return false;
        }
        if (entries.isEmpty()) {
            targets.remove(targetId);
        }
        return true;
    }

    /**
     * 静默移除目标全部状态.
     *
     * @return 被移除的状态数量
     */
    public synchronized int clearTarget(UUID targetId) {
        Objects.requireNonNull(targetId, "targetId");
        LinkedHashMap<ResourceLocation, Entry> removed = targets.remove(targetId);
        return removed == null ? 0 : removed.size();
    }

    /**
     * 用给定状态表整体替换目标账本（读档恢复用）；空表等价于移除目标条目.
     *
     * @throws IllegalArgumentException 任一状态时长小于 -1
     */
    public synchronized void replaceTarget(UUID targetId, Map<ResourceLocation, Integer> states) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(states, "states");
        for (Map.Entry<ResourceLocation, Integer> state : states.entrySet()) {
            Objects.requireNonNull(state.getKey(), "state id");
            EntityStateDefinition.validateDuration(Objects.requireNonNull(state.getValue(), "remainingTicks"));
        }
        targets.remove(targetId);
        if (states.isEmpty()) {
            return;
        }
        LinkedHashMap<ResourceLocation, Entry> entries = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Integer> state : states.entrySet()) {
            entries.put(state.getKey(), new Entry(state.getValue(), nextRevision()));
        }
        targets.put(targetId, entries);
    }

    /** 静默清空全部目标的全部状态. */
    public synchronized void clearAll() {
        targets.clear();
    }

    /**
     * 返回本 tick 到期推进使用的稳定快照：目标按账本顺序, 状态按首次加入顺序, 每项携带当前剩余值与版本号.
     */
    public synchronized List<TickTarget> snapshotForTick() {
        if (targets.isEmpty()) {
            return List.of();
        }
        List<TickTarget> result = new ArrayList<>(targets.size());
        for (Map.Entry<UUID, LinkedHashMap<ResourceLocation, Entry>> target : targets.entrySet()) {
            List<StateEntry> entries = new ArrayList<>(target.getValue().size());
            for (Map.Entry<ResourceLocation, Entry> state : target.getValue().entrySet()) {
                Entry entry = state.getValue();
                entries.add(new StateEntry(state.getKey(), entry.remainingTicks, entry.revision));
            }
            result.add(new TickTarget(target.getKey(), List.copyOf(entries)));
        }
        return List.copyOf(result);
    }

    /**
     * 判断条目自快照以来是否未被刷新、移除或到期处理修改.
     */
    public synchronized boolean isUnchanged(UUID targetId, ResourceLocation stateId, long revision) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(stateId, "stateId");
        Entry entry = find(targetId, stateId);
        return entry != null && entry.revision == revision;
    }

    /**
     * 仅当条目仍保持给定版本且剩余值大于 1 时递减一次, 并把版本推进到新值.
     *
     * @return 确实递减返回 true；条目已变化、已不存在或不应递减时返回 false
     */
    public synchronized boolean decrementIfUnchanged(UUID targetId, ResourceLocation stateId, long revision) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(stateId, "stateId");
        Entry entry = find(targetId, stateId);
        if (entry == null || entry.revision != revision || entry.remainingTicks <= 1) {
            return false;
        }
        entry.remainingTicks--;
        entry.revision = nextRevision();
        return true;
    }

    /**
     * 仅当条目仍保持给定版本且剩余值为 0 或 1 时移除.
     *
     * @return 确实移除并到期返回 true；条目已变化、已不存在或未到期时返回 false
     */
    public synchronized boolean expireIfUnchanged(UUID targetId, ResourceLocation stateId, long revision) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(stateId, "stateId");
        Entry entry = find(targetId, stateId);
        if (entry == null || entry.revision != revision || entry.remainingTicks < 0 || entry.remainingTicks > 1) {
            return false;
        }
        return remove(targetId, stateId);
    }

    /**
     * tick 推进候选条目的快照记录.
     *
     * @param stateId        状态 id
     * @param remainingTicks 快照时的剩余时长
     * @param revision       快照时的内部版本号
     */
    public record StateEntry(ResourceLocation stateId, int remainingTicks, long revision) {

        public StateEntry {
            Objects.requireNonNull(stateId, "stateId");
            if (remainingTicks < -1) {
                throw new IllegalArgumentException("remainingTicks must be -1 or >= 0, got " + remainingTicks);
            }
        }
    }

    /**
     * 一个目标在 tick 快照中的候选条目列表.
     *
     * @param targetId 目标实体 UUID
     * @param entries  按首次加入顺序排列的条目快照
     */
    public record TickTarget(UUID targetId, List<StateEntry> entries) {

        public TickTarget {
            Objects.requireNonNull(targetId, "targetId");
            Objects.requireNonNull(entries, "entries");
            entries = List.copyOf(entries);
        }
    }

    private static final class Entry {

        private int remainingTicks;
        private long revision;

        private Entry(int remainingTicks, long revision) {
            this.remainingTicks = remainingTicks;
            this.revision = revision;
        }
    }

    private Entry find(UUID targetId, ResourceLocation stateId) {
        LinkedHashMap<ResourceLocation, Entry> entries = targets.get(targetId);
        return entries == null ? null : entries.get(stateId);
    }

    private Map<ResourceLocation, Integer> snapshot(LinkedHashMap<ResourceLocation, Entry> entries) {
        LinkedHashMap<ResourceLocation, Integer> snapshot = new LinkedHashMap<>(entries.size());
        for (Map.Entry<ResourceLocation, Entry> entry : entries.entrySet()) {
            snapshot.put(entry.getKey(), entry.getValue().remainingTicks);
        }
        return Collections.unmodifiableMap(snapshot);
    }

    private long nextRevision() {
        revisionCounter++;
        if (revisionCounter <= 0L) {
            revisionCounter = 1L;
        }
        return revisionCounter;
    }
}