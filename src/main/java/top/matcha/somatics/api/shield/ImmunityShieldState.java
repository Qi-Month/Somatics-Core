package top.matcha.somatics.api.shield;

import java.util.Objects;

/**
 * 免伤屏障的只读运行期快照.
 *
 * @param spec           免伤屏障规格
 * @param remainingTicks 剩余持续时长：负数永久, 非负为剩余 tick 数
 */
public record ImmunityShieldState(ImmunityShieldSpec spec, int remainingTicks) implements ShieldState {

    public ImmunityShieldState {
        Objects.requireNonNull(spec, "spec");
    }
}