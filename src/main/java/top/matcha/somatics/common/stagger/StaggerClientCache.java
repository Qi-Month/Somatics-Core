package top.matcha.somatics.common.stagger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import top.matcha.somatics.api.stagger.StaggerState;

/**
 * 客户端硬直快照缓存：按客户端实体数字 id 保存完整活跃硬直列表并提供本地倒计时.
 */
public final class StaggerClientCache {

    private static final Map<Integer, List<StaggerState>> STATES = new HashMap<>();

    private StaggerClientCache() {
    }

    /**
     * 用服务端完整快照替换指定客户端实体的硬直列表；空快照清除缓存.
     */
    public static synchronized void replace(int entityId, List<StaggerState> states) {
        Objects.requireNonNull(states, "states");
        if (states.isEmpty()) {
            STATES.remove(entityId);
            return;
        }
        List<StaggerState> copy = new ArrayList<>(states.size());
        for (StaggerState state : states) {
            copy.add(Objects.requireNonNull(state, "state"));
        }
        STATES.put(entityId, List.copyOf(copy));
    }

    /** 返回指定客户端实体的不可变有序快照. */
    public static synchronized List<StaggerState> snapshot(int entityId) {
        List<StaggerState> entries = STATES.get(entityId);
        return entries == null ? List.of() : entries;
    }

    /** 返回最高优先级（主导）条目. */
    public static synchronized Optional<StaggerState> dominant(int entityId) {
        List<StaggerState> entries = STATES.get(entityId);
        if (entries == null || entries.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(entries.get(0));
    }

    /** 当前有缓存条目的客户端实体 id 集合. */
    public static synchronized Set<Integer> trackedEntityIds() {
        return STATES.isEmpty() ? Set.of() : Collections.unmodifiableSet(Set.copyOf(STATES.keySet()));
    }

    /** 清除指定客户端实体的硬直缓存. */
    public static synchronized void removeEntity(int entityId) {
        STATES.remove(entityId);
    }

    /** 每个 client tick 末调用：所有条目剩余时长减一, 到 0 即移除. */
    public static synchronized void tickCountdown() {
        Iterator<Map.Entry<Integer, List<StaggerState>>> targetIterator = STATES.entrySet().iterator();
        while (targetIterator.hasNext()) {
            Map.Entry<Integer, List<StaggerState>> target = targetIterator.next();
            List<StaggerState> next = new ArrayList<>(target.getValue().size());
            for (StaggerState state : target.getValue()) {
                int remaining = state.remainingTicks() - 1;
                if (remaining > 0) {
                    next.add(new StaggerState(state.typeId(), state.typePriority(), state.level(), state.totalTicks(),
                            remaining, state.knockback(), state.sourceId()));
                }
            }
            if (next.isEmpty()) {
                targetIterator.remove();
            } else {
                target.setValue(List.copyOf(next));
            }
        }
    }

    /** 清空全部客户端缓存（断开连接或切换世界时调用）. */
    public static synchronized void clearAll() {
        STATES.clear();
    }
}