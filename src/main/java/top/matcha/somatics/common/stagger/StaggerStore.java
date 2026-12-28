package top.matcha.somatics.common.stagger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import top.matcha.somatics.api.damage.ImpactLevel;
import top.matcha.somatics.api.stagger.StaggerResolution;
import top.matcha.somatics.api.stagger.StaggerState;

/**
 * 按实体 UUID 存储多个同时生效硬直的纯内存账本.
 *
 * <p>生效优先级先比较类型优先级, 再比较冲击等级; 新冲击会移除同级或更低级的现存条目,
 * 并保留严格高于它的条目不打断. 同类型同来源再次施加替换旧条目. 结算时所有条目独立倒计时,
 * 账本按优先级从高到低、同级按最近施加顺序输出.</p>
 */
public final class StaggerStore {

    private final Map<UUID, List<Entry>> targets = new LinkedHashMap<>();
    private long sequenceCounter;

    /**
     * 提交一个有效硬直结果；没有硬直时返回空.
     *
     * @param targetId 目标 UUID
     * @param sourceId 来源标识
     * @param resolution 已计算且通过霸体/抗性的结果
     * @return 新条目快照；finalTicks <= 0 时返回 empty
     */
    public synchronized Optional<StaggerState> submit(UUID targetId, ResourceLocation sourceId,
                                                       StaggerResolution resolution) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(sourceId, "sourceId");
        Objects.requireNonNull(resolution, "resolution");
        if (!resolution.hardStagger()) {
            return Optional.empty();
        }
        Entry candidate = new Entry(resolution.typeId(), resolution.typePriority(), resolution.level(),
                resolution.finalTicks(), resolution.knockback(), sourceId, ++sequenceCounter);
        List<Entry> entries = targets.get(targetId);
        if (entries == null) {
            entries = new ArrayList<>();
            targets.put(targetId, entries);
        }
        entries.removeIf(entry -> {
            return entry.typeId.equals(candidate.typeId) && entry.sourceId.equals(candidate.sourceId);
        });
        entries.removeIf(entry -> {
            return comparePriority(entry, candidate) <= 0;
        });
        entries.add(candidate);
        entries.sort((left, right) -> {
            int byPriority = comparePriority(right, left);
            if (byPriority != 0) {
                return byPriority;
            }
            return Long.compare(right.sequence, left.sequence);
        });
        return Optional.of(candidate.snapshot());
    }

    private static int comparePriority(Entry left, Entry right) {
        return StaggerState.comparePriority(left.typePriority, left.level, right.typePriority, right.level);
    }

    /** 返回目标全部活跃硬直的不可变有序快照（优先级从高到低）.
     */
    public synchronized List<StaggerState> snapshot(UUID targetId) {
        Objects.requireNonNull(targetId, "targetId");
        List<Entry> entries = targets.get(targetId);
        if (entries == null || entries.isEmpty()) {
            return List.of();
        }
        List<StaggerState> snapshot = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            snapshot.add(entry.snapshot());
        }
        return List.copyOf(snapshot);
    }

    /** 返回最高优先级（主导）条目快照. */
    public synchronized Optional<StaggerState> dominant(UUID targetId) {
        Objects.requireNonNull(targetId, "targetId");
        List<Entry> entries = targets.get(targetId);
        if (entries == null || entries.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(entries.get(0).snapshot());
    }

    /** 目标是否有任何活跃硬直. */
    public synchronized boolean has(UUID targetId) {
        Objects.requireNonNull(targetId, "targetId");
        List<Entry> entries = targets.get(targetId);
        return entries != null && !entries.isEmpty();
    }

    /**
     * 移除目标全部硬直（不发布通知事件；由运行期负责同步）.
     *
     * @return 实际移除条目数
     */
    public synchronized int clearTarget(UUID targetId) {
        Objects.requireNonNull(targetId, "targetId");
        List<Entry> removed = targets.remove(targetId);
        return removed == null ? 0 : removed.size();
    }

    /**
     * 移除目标上来自指定来源的全部硬直条目.
     *
     * @return 实际移除条目数
     */
    public synchronized int clearBySource(UUID targetId, ResourceLocation sourceId) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(sourceId, "sourceId");
        List<Entry> entries = targets.get(targetId);
        if (entries == null) {
            return 0;
        }
        int before = entries.size();
        entries.removeIf(entry -> {
            return entry.sourceId.equals(sourceId);
        });
        if (entries.isEmpty()) {
            targets.remove(targetId);
        }
        return before - entries.size();
    }

    /** 清除全部目标全部硬直. */
    public synchronized void clearAll() {
        targets.clear();
    }

    /**
     * 服务端 tick 末推进全部条目的剩余时长；所有条目同时递减, 到 0 即移除.
     *
     * @return 有变化的 target UUID 列表（按账本顺序）
     */
    public synchronized List<UUID> tick() {
        if (targets.isEmpty()) {
            return List.of();
        }
        List<UUID> changed = new ArrayList<>();
        java.util.Iterator<Map.Entry<UUID, List<Entry>>> iterator = targets.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, List<Entry>> target = iterator.next();
            List<Entry> entries = target.getValue();
            boolean targetChanged = false;
            java.util.Iterator<Entry> entryIterator = entries.iterator();
            while (entryIterator.hasNext()) {
                Entry entry = entryIterator.next();
                if (entry.remainingTicks <= 1) {
                    entryIterator.remove();
                    targetChanged = true;
                } else {
                    entry.remainingTicks--;
                }
            }
            if (entries.isEmpty()) {
                iterator.remove();
            }
            if (targetChanged) {
                changed.add(target.getKey());
            }
        }
        return List.copyOf(changed);
    }

    /** 返回目标 UUID 的不可变集合快照. */
    public synchronized List<UUID> trackedTargets() {
        return targets.isEmpty() ? List.of() : List.copyOf(targets.keySet());
    }

    /** 清空全部并重置内部施加顺序计数（仅供自检隔离）. */
    synchronized void resetSequenceForTests() {
        sequenceCounter = 0L;
    }

    private static final class Entry {

        private final ResourceLocation typeId;
        private final int typePriority;
        private final ImpactLevel level;
        private final int totalTicks;
        private int remainingTicks;
        private final Vec3 knockback;
        private final ResourceLocation sourceId;
        private final long sequence;

        private Entry(ResourceLocation typeId, int typePriority, ImpactLevel level,
                      int totalTicks, Vec3 knockback, ResourceLocation sourceId, long sequence) {
            this.typeId = typeId;
            this.typePriority = typePriority;
            this.level = level;
            this.totalTicks = totalTicks;
            this.remainingTicks = totalTicks;
            this.knockback = knockback;
            this.sourceId = sourceId;
            this.sequence = sequence;
        }

        private StaggerState snapshot() {
            return new StaggerState(typeId, typePriority, level, totalTicks, remainingTicks, knockback, sourceId);
        }
    }
}