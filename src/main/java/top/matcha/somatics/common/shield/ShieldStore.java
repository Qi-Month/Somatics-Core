package top.matcha.somatics.common.shield;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.shield.DurabilityHitResult;
import top.matcha.somatics.api.shield.DurabilityShieldSpec;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ImmunityShieldSpec;
import top.matcha.somatics.api.shield.ImmunityShieldState;
import top.matcha.somatics.api.shield.ShieldResolver;
import top.matcha.somatics.api.shield.ShieldSpec;
import top.matcha.somatics.api.shield.ShieldState;
import top.matcha.somatics.api.shield.ShieldType;

/**
 * 按实体 UUID 存储护盾的内存账本, 最多每目标一层.
 *
 * <p>同一目标已有护盾时再次添加直接抛出 {@link IllegalStateException}, 不自动叠加或顶替；
 * 状态切换或护盾被打碎时由调用方/账本先移除, 再添加新状态对应的护盾.
 * 时长语义与修正器账本一致：剩余时长为负表示永久；0 与 1 都在当前 tick 末的 {@link #tick()} 中移除;
 * 正数每次 {@link #tick()} 递减一, 降到 0 即移除.</p>
 *
 * <p>本类为纯内存账本, 不依赖 Forge 运行期, 可在纯 JVM 自检中直接驱动；持久化与网络同步由后续步骤补全.</p>
 */
public final class ShieldStore {

    private final Map<UUID, Entry> shields = new LinkedHashMap<>();

    /**
     * 为目标添加唯一的一层护盾.
     *
     * @param targetId 目标实体 UUID
     * @param spec     护盾规格
     * @throws IllegalStateException 目标已有护盾
     */
    public synchronized void add(UUID targetId, ShieldSpec spec) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(spec, "spec");
        Entry existing = shields.get(targetId);
        if (existing != null) {
            throw new IllegalStateException("Target " + targetId + " already has an active shield from "
                    + existing.spec.sourceId() + "; at most one shield per target is allowed");
        }
        shields.put(targetId, new Entry(spec));
    }

    /**
     * 移除指定目标上指定来源的护盾.
     *
     * @param targetId 目标实体 UUID
     * @param sourceId 来源 id
     * @return 确实移除返回 true；目标没有护盾或来源不匹配返回 false
     */
    public synchronized boolean remove(UUID targetId, ResourceLocation sourceId) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(sourceId, "sourceId");
        Entry existing = shields.get(targetId);
        if (existing == null || !existing.spec.sourceId().equals(sourceId)) {
            return false;
        }
        shields.remove(targetId);
        return true;
    }

    /**
     * 清除目标当前护盾（不校验来源）.
     *
     * @param targetId 目标实体 UUID
     * @return 确实移除返回 true
     */
    public synchronized boolean clearTarget(UUID targetId) {
        Objects.requireNonNull(targetId, "targetId");
        return shields.remove(targetId) != null;
    }

    /**
     * 查询目标当前护盾快照.
     *
     * @param targetId 目标实体 UUID
     * @return 护盾快照；无护盾为空
     */
    public synchronized Optional<ShieldState> get(UUID targetId) {
        Objects.requireNonNull(targetId, "targetId");
        Entry entry = shields.get(targetId);
        return entry == null ? Optional.empty() : Optional.of(entry.snapshot());
    }

    /**
     * 查询目标是否持有护盾.
     *
     * @param targetId 目标实体 UUID
     * @return 有护盾返回 true
     */
    public synchronized boolean has(UUID targetId) {
        Objects.requireNonNull(targetId, "targetId");
        return shields.containsKey(targetId);
    }

    /**
     * 查询指定来源的耐久护盾剩余耐久.
     *
     * @param targetId 目标实体 UUID
     * @param sourceId 来源 id
     * @return 匹配的耐久护盾当前耐久；无护盾, 来源不匹配或免伤屏障为空
     */
    public synchronized OptionalDouble getRemaining(UUID targetId, ResourceLocation sourceId) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(sourceId, "sourceId");
        Entry entry = shields.get(targetId);
        if (entry == null || !entry.spec.sourceId().equals(sourceId)
                || !(entry.spec instanceof DurabilityShieldSpec)) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(entry.remainingDurability);
    }

    /**
     * 对目标当前护盾结算一次命中造成的耐久伤害；耐久归零时立即移除该护盾.
     *
     * <p>仅对耐久护盾有效；目标没有护盾或当前为免伤屏障时返回空且不修改任何状态.
     * 不触碰宿主血量, 部位耐久, 冲击或积蓄.</p>
     *
     * @param targetId 目标实体 UUID
     * @param damage   本次命中对护盾的伤害, 有限且 >= 0
     * @return 结算结果；没有耐久护盾时为空
     */
    public synchronized Optional<DurabilityHitResult> damageDurability(UUID targetId, double damage) {
        Objects.requireNonNull(targetId, "targetId");
        Entry entry = shields.get(targetId);
        if (entry == null || entry.spec.type() != ShieldType.DURABILITY) {
            return Optional.empty();
        }
        DurabilityHitResult result = ShieldResolver.applyDurabilityDamage(entry.durabilitySnapshot(), damage);
        entry.remainingDurability = result.remainingDurability();
        if (result.broken()) {
            shields.remove(targetId);
        }
        return Optional.of(result);
    }

    /**
     * 服务端 tick 末推进全部护盾的到期计时：移除时长 0 与 1, 递减大于 1 的正时长, 永久保持不变.
     *
     * @return 本次到期被移除的护盾列表（目标 UUID 与规格）, 供运行期触发 ShieldExpiredEvent
     */
    public synchronized List<ExpiredShield> tick() {
        List<ExpiredShield> expired = new ArrayList<>();
        Iterator<Map.Entry<UUID, Entry>> iterator = shields.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Entry> mapEntry = iterator.next();
            Entry entry = mapEntry.getValue();
            if (entry.remainingTicks < 0) {
                continue;
            }
            if (entry.remainingTicks <= 1) {
                expired.add(new ExpiredShield(mapEntry.getKey(), entry.spec));
                iterator.remove();
            } else {
                entry.remainingTicks--;
            }
        }
        return List.copyOf(expired);
    }

    /**
     * 清除全部目标的护盾.
     */
    public synchronized void clearAll() {
        shields.clear();
    }

    /**
     * 到期被移除的护盾记录.
     *
     * @param targetId 目标实体 UUID
     * @param spec     到期护盾规格
     */
    public record ExpiredShield(UUID targetId, ShieldSpec spec) {

        public ExpiredShield {
            Objects.requireNonNull(targetId, "targetId");
            Objects.requireNonNull(spec, "spec");
        }
    }

    private static final class Entry {

        private final ShieldSpec spec;
        private int remainingTicks;
        private double remainingDurability;

        private Entry(ShieldSpec spec) {
            this.spec = spec;
            this.remainingTicks = spec.durationTicks();
            if (spec instanceof DurabilityShieldSpec) {
                this.remainingDurability = ((DurabilityShieldSpec) spec).maxDurability();
            } else {
                this.remainingDurability = 0.0D;
            }
        }

        private ShieldState snapshot() {
            if (spec instanceof ImmunityShieldSpec) {
                return new ImmunityShieldState((ImmunityShieldSpec) spec, remainingTicks);
            }
            return durabilitySnapshot();
        }

        private DurabilityShieldState durabilitySnapshot() {
            return new DurabilityShieldState((DurabilityShieldSpec) spec, remainingTicks, remainingDurability);
        }
    }
}