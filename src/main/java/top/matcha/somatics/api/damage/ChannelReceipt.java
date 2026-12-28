package top.matcha.somatics.api.damage;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * 单个伤害通道在回执中的只读结果.
 *
 * <p>{@code hitzonePercent} 为 HITZONE 阶段实际采用的有效肉质/属性吸收百分比（0..100）;
 * 固定/百分比总血通道或带 IGNORE_HITZONE 的通道未采用肉质时记为 100.
 * 耐久护盾命中时 {@code finalDamage} 是该通道按护盾肉质算出的取整值（供诊断与表现）, 而
 * {@link HitReceipt#finalDamage()} 仍为本体最终伤害（护盾命中时为 0）.</p>
 *
 * @param channelId       通道 id
 * @param rawDamage       通道原始伤害
 * @param flags           通道标志快照
 * @param hitzonePercent  HITZONE 实际采用的肉质/吸收百分比, 0..100
 * @param afterHitzone    肉质步骤后的数值
 * @param afterDefense    防御步骤后的数值
 * @param afterResistance 耐性步骤后的数值
 * @param afterModifiers  受伤修正步骤后的数值（>= 0）
 * @param finalDamage     最终整数伤害（>= 0）
 */
public record ChannelReceipt(ResourceLocation channelId,
                             float rawDamage,
                             Set<DamageFlag> flags,
                             int hitzonePercent,
                             float afterHitzone,
                             float afterDefense,
                             float afterResistance,
                             float afterModifiers,
                             int finalDamage) {

    public ChannelReceipt {
        Objects.requireNonNull(channelId, "channelId");
        requireNonNegativeFinite(rawDamage, "rawDamage");
        Objects.requireNonNull(flags, "flags");
        Set<DamageFlag> flagCopy = EnumSet.noneOf(DamageFlag.class);
        for (DamageFlag flag : flags) {
            flagCopy.add(Objects.requireNonNull(flag, "damage flag"));
        }
        flags = Collections.unmodifiableSet(flagCopy);
        if (hitzonePercent < 0 || hitzonePercent > 100) {
            throw new IllegalArgumentException("hitzonePercent must be within 0..100, got " + hitzonePercent);
        }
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