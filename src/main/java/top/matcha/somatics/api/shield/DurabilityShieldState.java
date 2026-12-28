package top.matcha.somatics.api.shield;

import java.util.Objects;

/**
 * 耐久护盾部位的只读运行期快照.
 *
 * @param spec                耐久护盾规格
 * @param remainingTicks      剩余持续时长：负数永久, 非负为剩余 tick 数
 * @param remainingDurability 当前剩余耐久, 有限且位于 [0, maxDurability]
 */
public record DurabilityShieldState(DurabilityShieldSpec spec, int remainingTicks, double remainingDurability)
        implements ShieldState {

    public DurabilityShieldState {
        Objects.requireNonNull(spec, "spec");
        if (!Double.isFinite(remainingDurability) || remainingDurability < 0.0D
                || remainingDurability > spec.maxDurability()) {
            throw new IllegalArgumentException("remainingDurability must be finite and within 0.."
                    + spec.maxDurability() + ", got " + remainingDurability);
        }
    }
}