package top.matcha.somatics.api.damage;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 受击结算的 tick 级去重表（纯 Java, 不依赖实体或世界）.
 *
 * <p>键为 (tick, dedupeKey 身份, 目标 UUID, 目标范围). dedupeKey 按对象身份（==）比较,
 * 为空时由管线以 DamagePacket 实例本身作为标识；目标范围为部位 id、无部位哨兵或
 * 耐久护盾目标（来源 id + 护盾碰撞箱下标）, 因此贯通投射物对护盾与对本体、仍至对护盾不同碰撞箱的
 * 命中不会互相吞掉. 同一 tick 内首次出现即登记并返回 true；重复返回 false.
 * 服务端 tick 末由运行期监听清理, 或下一次不同 gameTime 的登记自动清空.</p>
 */
public final class DamageDedupeTable {

    private final Set<EntryKey> seen = new LinkedHashSet<>();
    private long tick;
    private boolean hasTick;

    /**
     * 推进到指定 gameTime：与上次不同则清空本表.
     *
     * @param gameTime 当前服务端 tick 或测试用 tick 序号
     */
    public synchronized void beginTick(long gameTime) {
        if (!hasTick || tick != gameTime) {
            seen.clear();
            tick = gameTime;
            hasTick = true;
        }
    }

    /**
     * 在指定 tick 下登记一次命中; 已存在相同键返回 false（重复）.
     *
     * @param gameTime  当前 tick
     * @param dedupeKey 同一次伤害标识（非 null；调用方以包实例兜底空值）
     * @param targetId  目标实体 UUID
     * @param scope     目标范围标识（部位 id / 哨兵 / 护盾目标）
     * @return 首次登记返回 true；重复返回 false
     */
    public synchronized boolean register(long gameTime, Object dedupeKey, UUID targetId, Object scope) {
        Objects.requireNonNull(dedupeKey, "dedupeKey");
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(scope, "scope");
        beginTick(gameTime);
        return seen.add(new EntryKey(dedupeKey, targetId, scope));
    }

    /**
     * 清空去重表（服务端 tick 末/停服调用）.
     */
    public synchronized void clear() {
        seen.clear();
        hasTick = false;
    }

    /**
     * 当前 tick 已登记条目数.
     *
     * @return 条目数
     */
    public synchronized int size() {
        return seen.size();
    }

    private static final class EntryKey {

        private final Object dedupeKey;
        private final UUID targetId;
        private final Object scope;
        private final int hash;

        private EntryKey(Object dedupeKey, UUID targetId, Object scope) {
            this.dedupeKey = dedupeKey;
            this.targetId = targetId;
            this.scope = scope;
            this.hash = 31 * (31 * System.identityHashCode(dedupeKey) + targetId.hashCode()) + scope.hashCode();
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof EntryKey)) {
                return false;
            }
            EntryKey key = (EntryKey) other;
            return dedupeKey == key.dedupeKey && targetId.equals(key.targetId) && scope.equals(key.scope);
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }
}