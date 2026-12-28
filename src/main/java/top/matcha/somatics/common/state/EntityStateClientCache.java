package top.matcha.somatics.common.state;

import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * 客户端实体状态快照缓存：按客户端实体数字 id 存储服务端同步来的活跃状态, 并提供本地倒计时.
 *
 * <p>本类不引用客户端专有类, 可在纯 JVM 自检中直接驱动；只有客户端接收器调用它.
 * 每次 {@link #replace} 用完整快照覆盖实体当前状态；{@link #tickCountdown} 每个 client tick 将正数剩余时长减一,
 * 为 1 时移除, 永久状态（-1）保持不变.</p>
 */
public final class EntityStateClientCache {

    private static final Map<Integer, LinkedHashMap<ResourceLocation, Integer>> STATES = new HashMap<>();

    private EntityStateClientCache() {
    }

    /**
     * 用服务端完整快照替换指定客户端实体的状态集合；空快照清除该实体的缓存.
     *
     * @throws IllegalArgumentException 任一剩余时长小于 -1
     */
    public static synchronized void replace(int entityId, Map<ResourceLocation, Integer> states) {
        Objects.requireNonNull(states, "states");
        LinkedHashMap<ResourceLocation, Integer> copy = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Integer> state : states.entrySet()) {
            Objects.requireNonNull(state.getKey(), "state id");
            Integer remaining = Objects.requireNonNull(state.getValue(), "remainingTicks");
            if (remaining < -1) {
                throw new IllegalArgumentException("remainingTicks must be -1 or >= 0, got " + remaining);
            }
            copy.put(state.getKey(), remaining);
        }
        if (copy.isEmpty()) {
            STATES.remove(entityId);
        } else {
            STATES.put(entityId, copy);
        }
    }

    /** 查询客户端实体是否处于指定状态. */
    public static synchronized boolean has(int entityId, ResourceLocation stateId) {
        Objects.requireNonNull(stateId, "stateId");
        LinkedHashMap<ResourceLocation, Integer> entries = STATES.get(entityId);
        return entries != null && entries.containsKey(stateId);
    }

    /** 查询客户端实体指定状态的本地剩余时长快照. */
    public static synchronized OptionalInt getRemaining(int entityId, ResourceLocation stateId) {
        Objects.requireNonNull(stateId, "stateId");
        LinkedHashMap<ResourceLocation, Integer> entries = STATES.get(entityId);
        Integer remaining = entries == null ? null : entries.get(stateId);
        return remaining == null ? OptionalInt.empty() : OptionalInt.of(remaining);
    }

    /** 返回指定客户端实体活跃状态的不可变有序快照. */
    public static synchronized Map<ResourceLocation, Integer> snapshot(int entityId) {
        LinkedHashMap<ResourceLocation, Integer> entries = STATES.get(entityId);
        return entries == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(entries));
    }

    /** 返回当前有缓存条目的客户端实体 id 集合（用于清理已不存在的实体）.
     */
    public static synchronized Set<Integer> trackedEntityIds() {
        return STATES.isEmpty() ? Set.of() : Collections.unmodifiableSet(Set.copyOf(STATES.keySet()));
    }

    /** 清除指定客户端实体的状态缓存. */
    public static synchronized void removeEntity(int entityId) {
        STATES.remove(entityId);
    }

    /** 每个 client tick 末调用：正数剩余时长减一, 到 1 即移除；永久状态保持 -1. */
    public static synchronized void tickCountdown() {
        Iterator<Map.Entry<Integer, LinkedHashMap<ResourceLocation, Integer>>> targetIterator = STATES.entrySet().iterator();
        while (targetIterator.hasNext()) {
            LinkedHashMap<ResourceLocation, Integer> entries = targetIterator.next().getValue();
            Iterator<Map.Entry<ResourceLocation, Integer>> iterator = entries.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<ResourceLocation, Integer> entry = iterator.next();
                int remaining = entry.getValue();
                if (remaining == -1) {
                    continue;
                }
                if (remaining <= 1) {
                    iterator.remove();
                } else {
                    entry.setValue(remaining - 1);
                }
            }
            if (entries.isEmpty()) {
                targetIterator.remove();
            }
        }
    }

    /** 清空全部客户端实体状态缓存（断开连接或切换世界时调用）. */
    public static synchronized void clearAll() {
        STATES.clear();
    }
}