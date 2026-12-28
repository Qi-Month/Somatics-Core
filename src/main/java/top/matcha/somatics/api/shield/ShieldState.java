package top.matcha.somatics.api.shield;

import net.minecraft.resources.ResourceLocation;

/**
 * 护盾运行期只读快照：{@link ImmunityShieldState} 或 {@link DurabilityShieldState}.
 */
public sealed interface ShieldState permits ImmunityShieldState, DurabilityShieldState {

    /**
     * 添加时使用的规格.
     *
     * @return 规格
     */
    ShieldSpec spec();

    /**
     * 剩余持续时长（tick）.
     *
     * @return 负数表示永久, 非负为剩余 tick 数
     */
    int remainingTicks();

    /**
     * 护盾类型.
     *
     * @return 类型
     */
    default ShieldType type() {
        return spec().type();
    }

    /**
     * 护盾来源 id.
     *
     * @return 来源 id
     */
    default ResourceLocation sourceId() {
        return spec().sourceId();
    }
}