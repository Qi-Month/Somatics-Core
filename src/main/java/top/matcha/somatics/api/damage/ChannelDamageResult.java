package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/**
 * 单个伤害通道经过数值内核各步骤后的只读结果.
 *
 * <p>afterHitzone / afterDefense / afterResistance / afterModifiers 依次是累计到该步骤后的通道数值
 * （固定与百分比总血通道跳过肉质/防御/耐性, 被跳过的步骤保持上一步数值）；finalDamage 是最终值按
 * {@code x<=0 -> 0; 否则 max(1, floor(x+0.5))} 取整的结果. 护盾不参与本内核, 由护盾子系统另行处理.</p>
 *
 * @param channelId       通道 id
 * @param afterHitzone    肉质/吸收步骤后的数值
 * @param afterDefense    防御或耐性步骤后的数值
 * @param afterResistance 属性耐性步骤后的数值（物理通道与 afterDefense 相同）
 * @param afterModifiers  受伤修正器链并取 max(0, x) 后的数值
 * @param finalDamage     最终整数伤害, 非负
 */
public record ChannelDamageResult(ResourceLocation channelId,
                                  double afterHitzone,
                                  double afterDefense,
                                  double afterResistance,
                                  double afterModifiers,
                                  int finalDamage) {

    public ChannelDamageResult {
        Objects.requireNonNull(channelId, "channelId");
        requireNonNegativeFinite(afterHitzone, "afterHitzone");
        requireNonNegativeFinite(afterDefense, "afterDefense");
        requireNonNegativeFinite(afterResistance, "afterResistance");
        requireNonNegativeFinite(afterModifiers, "afterModifiers");
        if (finalDamage < 0) {
            throw new IllegalArgumentException("finalDamage must be >= 0, got " + finalDamage);
        }
    }

    private static void requireNonNegativeFinite(double value, String name) {
        if (!Double.isFinite(value) || value < 0.0D) {
            throw new IllegalArgumentException(name + " must be finite and >= 0, got " + value);
        }
    }
}