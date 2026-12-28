package top.matcha.somatics.api.shield;

import net.minecraft.resources.ResourceLocation;

/**
 * 护盾规格（不可变）的封闭层次：{@link ImmunityShieldSpec} 或 {@link DurabilityShieldSpec}.
 *
 * <p>持续时间语义与修正器一致：{@code durationTicks < 0} 为永久直到手动移除或所属状态退出;
 * {@code 0} 与 {@code 1} 都在当前服务端 tick 结束（END 阶段）移除; {@code > 0} 为持续该数量的服务端 tick.
 * 一个目标同一时刻最多持有一个护盾.</p>
 */
public sealed interface ShieldSpec permits ImmunityShieldSpec, DurabilityShieldSpec {

    /**
     * 护盾来源标识, 用于移除, 查询与后续事件.
     *
     * @return 来源 id
     */
    ResourceLocation sourceId();

    /**
     * 护盾类型.
     *
     * @return 类型
     */
    ShieldType type();

    /**
     * 添加时声明的持续时长（tick）.
     *
     * @return 时长：负数永久, 0 当前 tick 末到期, 正数 tick 数
     */
    int durationTicks();
}