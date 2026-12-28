package top.matcha.somatics.api.shield;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import top.matcha.somatics.common.shield.ShieldRuntime;

/**
 * 怪物护盾的对外 API（服务端权威）.
 *
 * <p>模型：护盾分两类——{@link ShieldType#IMMUNITY} 免伤屏障（整击无效, 含投射物处置）与
 * {@link ShieldType#DURABILITY} 耐久护盾部位（独立碰撞箱与耐久池, 命中只扣护盾耐久, 不扣本体血量）.
 * 一个目标同一时刻最多一层护盾；转状态或打碎后由调用方移除, 再按新状态添加.
 * 当前仅内存存储且只接受服务端实体；客户端同步与持久化随管线步骤补全.</p>
 */
public final class DamageShieldApi {

    private DamageShieldApi() {
    }

    /**
     * 为目标添加唯一的一层护盾；目标已有护盾时抛出 {@link IllegalStateException}.
     * 成功写入账本后发布 {@link ShieldCreatedEvent}；失败时不发布事件.
     *
     * @param target 目标实体（服务端）
     * @param spec   护盾规格
     */
    public static void addShield(LivingEntity target, ShieldSpec spec) {
        requireServerTarget(target);
        Objects.requireNonNull(spec, "spec");
        ShieldRuntime.store().add(target.getUUID(), spec);
        MinecraftForge.EVENT_BUS.post(new ShieldCreatedEvent(target, spec));
    }

    /**
     * 移除指定目标上指定来源的护盾（状态退出或手动驱散时调用）.
     *
     * @param target   目标实体（服务端）
     * @param sourceId 来源 id
     * @return 确实移除返回 true
     */
    public static boolean removeShield(LivingEntity target, ResourceLocation sourceId) {
        requireServerTarget(target);
        Objects.requireNonNull(sourceId, "sourceId");
        return ShieldRuntime.store().remove(target.getUUID(), sourceId);
    }

    /**
     * 清除目标当前护盾（不校验来源）.
     *
     * @param target 目标实体（服务端）
     * @return 确实移除返回 true
     */
    public static boolean clearShield(LivingEntity target) {
        requireServerTarget(target);
        return ShieldRuntime.store().clearTarget(target.getUUID());
    }

    /**
     * 查询目标当前护盾快照.
     *
     * @param target 目标实体（服务端）
     * @return 护盾快照；无护盾为空
     */
    public static Optional<ShieldState> getShield(LivingEntity target) {
        requireServerTarget(target);
        return ShieldRuntime.store().get(target.getUUID());
    }

    /**
     * 返回目标当前护盾的不可变列表（单层模型下大小为 0 或 1）.
     *
     * @param target 目标实体（服务端）
     * @return 0 或 1 个元素的不可变列表
     */
    public static List<ShieldState> getShields(LivingEntity target) {
        requireServerTarget(target);
        Optional<ShieldState> state = ShieldRuntime.store().get(target.getUUID());
        if (state.isEmpty()) {
            return List.of();
        }
        return List.of(state.get());
    }

    /**
     * 查询目标是否持有护盾.
     *
     * @param target 目标实体（服务端）
     * @return 有护盾返回 true
     */
    public static boolean hasShield(LivingEntity target) {
        requireServerTarget(target);
        return ShieldRuntime.store().has(target.getUUID());
    }

    /**
     * 查询指定来源的耐久护盾剩余耐久.
     *
     * @param target   目标实体（服务端）
     * @param sourceId 来源 id
     * @return 匹配的耐久护盾剩余耐久；无护盾, 来源不匹配或免伤屏障为空
     */
    public static OptionalDouble getRemaining(LivingEntity target, ResourceLocation sourceId) {
        requireServerTarget(target);
        Objects.requireNonNull(sourceId, "sourceId");
        return ShieldRuntime.store().getRemaining(target.getUUID(), sourceId);
    }

    /**
     * 解析当前耐久护盾的世界空间碰撞箱.
     *
     * @param target      目标实体（服务端）
     * @param partialTick 渲染分数, 服务端固定以 1 调用
     * @return 不可变包围盒列表；无护盾或当前为免伤屏障时为空
     * @throws IllegalStateException 位置回调返回 null, 长度不等于 boxCount, 或包围盒为空/坐标非有限
     */
    public static List<AABB> getHitboxes(LivingEntity target, float partialTick) {
        requireServerTarget(target);
        if (!Float.isFinite(partialTick)) {
            throw new IllegalArgumentException("partialTick must be finite, got " + partialTick);
        }
        Optional<ShieldState> state = ShieldRuntime.store().get(target.getUUID());
        if (state.isEmpty() || !(state.get() instanceof DurabilityShieldState)) {
            return List.of();
        }
        DurabilityShieldState durability = (DurabilityShieldState) state.get();
        DurabilityShieldSpec spec = durability.spec();
        AABB[] boxes = spec.positioner().resolve(target, partialTick);
        if (boxes == null || boxes.length != spec.boxCount()) {
            throw new IllegalStateException("Shield positioner for " + spec.sourceId()
                    + " must return exactly " + spec.boxCount() + " boxes");
        }
        List<AABB> snapshot = new ArrayList<>(boxes.length);
        for (int index = 0; index < boxes.length; index++) {
            AABB box = boxes[index];
            if (box == null || !isFinite(box)) {
                throw new IllegalStateException("Shield positioner for " + spec.sourceId()
                        + " returned an invalid box at index " + index);
            }
            snapshot.add(box);
        }
        return List.copyOf(snapshot);
    }

    /**
     * 对目标当前耐久护盾结算一次命中伤害；耐久归零时立即移除护盾.
     *
     * <p>只改变护盾耐久, 不扣本体血量与本体部位耐久, 不触发冲击/积蓄. 没有护盾或当前为免伤屏障时
     * 返回空且无效果. 实际扣除后发布 {@link ShieldHitEvent}; 本次命中打碎护盾时随后发布
     * {@link ShieldBrokenEvent}. 传入的 damage 应为已经按护盾自身肉质与宿主减伤算出的护盾受击值
     * （见 {@link ShieldResolver#calculateDurabilityDamage}）, 本方法只负责扣耐久.</p>
     *
     * @param target 目标实体（服务端）
     * @param damage 本次命中对护盾的伤害, 有限且 >= 0
     * @return 结算结果；没有耐久护盾时为空
     */
    public static Optional<DurabilityHitResult> applyDurabilityDamage(LivingEntity target, double damage) {
        requireServerTarget(target);
        Optional<ShieldState> before = ShieldRuntime.store().get(target.getUUID());
        if (before.isEmpty() || !(before.get() instanceof DurabilityShieldState)) {
            return ShieldRuntime.store().damageDurability(target.getUUID(), damage);
        }
        DurabilityShieldState durability = (DurabilityShieldState) before.get();
        double remainingBefore = durability.remainingDurability();
        Optional<DurabilityHitResult> result = ShieldRuntime.store().damageDurability(target.getUUID(), damage);
        if (result.isPresent()) {
            MinecraftForge.EVENT_BUS.post(new ShieldHitEvent(target, durability.spec(), remainingBefore, result.get()));
            if (result.get().broken()) {
                MinecraftForge.EVENT_BUS.post(new ShieldBrokenEvent(target, durability.spec(), remainingBefore, result.get()));
            }
        }
        return result;
    }

    private static boolean isFinite(AABB box) {
        return Double.isFinite(box.minX) && Double.isFinite(box.minY) && Double.isFinite(box.minZ)
                && Double.isFinite(box.maxX) && Double.isFinite(box.maxY) && Double.isFinite(box.maxZ);
    }

    private static void requireServerTarget(LivingEntity target) {
        Objects.requireNonNull(target, "target");
        if (target.level().isClientSide()) {
            throw new IllegalStateException("Shields are stored server-side only");
        }
    }
}