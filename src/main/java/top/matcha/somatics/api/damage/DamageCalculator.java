package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.modifier.DefenseMath;
import top.matcha.somatics.api.modifier.ModifierChain;
import top.matcha.somatics.api.modifier.ModifierKeys;

/**
 * 受击侧伤害数值内核（纯 Java, 不依赖实体或世界）.
 *
 * <p>按管线数值模型逐通道计算：基数（raw 或百分比总血）→ 肉质/属性吸收 → 防御力或属性耐性 →
 * 受伤修正器链 → 最终取整; 各通道独立取整后求和. 中间量使用 double,
 * 最终取整规则为 {@code x<=0 -> 0}, 否则 {@code max(1, floor(x + 0.5))}.
 * 固定伤害（FIXED）与百分比总血伤害（PERCENT_MAX_HEALTH）跳过肉质/防御/耐性, 仍参与受伤修正.</p>
 *
 * <p>弹刀与护盾不在本类内实现：弹刀由后续阶段处理; 免伤屏障与耐久护盾部位由护盾子系统
 * （{@code top.matcha.somatics.api.shield}）判定, 在管线接入后先于本体数值结算决定整击无效或转交护盾部位.</p>
 */
public final class DamageCalculator {

    private DamageCalculator() {
    }

    /**
     * 计算整个伤害包各通道的数值结果.
     *
     * @param packet 伤害包（通道顺序即结果顺序）
     * @param input  目标数值快照
     * @return 各通道结果与最终总伤害
     * @throws IllegalArgumentException 通道未注册, 输入非有限, 或中途数值溢出
     */
    public static DamageCalculationResult calculate(DamagePacket packet, DamageCalculationInput input) {
        Objects.requireNonNull(packet, "packet");
        Objects.requireNonNull(input, "input");
        double baseDefense = input.baseStatValues().getOrDefault(ModifierKeys.DEFENSE, 0.0D);
        double effectiveDefense = DefenseMath.clampDefense(
                ModifierChain.applyForKey(baseDefense, input.statModifiers(), ModifierKeys.DEFENSE));
        double physicalMultiplier = DefenseMath.defenseMultiplier(effectiveDefense);
        Map<ResourceLocation, Double> resistanceMultipliers = new HashMap<>(2);
        List<ChannelDamageResult> results = new ArrayList<>(packet.channels().size());
        int totalFinalDamage = 0;
        for (DamageChannelEntry entry : packet.channels()) {
            ChannelDamageResult result = calculateChannel(entry, input, physicalMultiplier, resistanceMultipliers);
            results.add(result);
            totalFinalDamage = saturatingAdd(totalFinalDamage, result.finalDamage());
        }
        return new DamageCalculationResult(results, totalFinalDamage);
    }

    private static ChannelDamageResult calculateChannel(DamageChannelEntry entry, DamageCalculationInput input,
                                                        double physicalMultiplier,
                                                        Map<ResourceLocation, Double> resistanceMultipliers) {
        DamageChannelDefinition definition = DamageChannelRegistry.get(entry.channelId())
                .orElseThrow(() -> {
                    return new IllegalArgumentException("Unregistered damage channel: " + entry.channelId());
                });
        Set<DamageFlag> flags = entry.flags();
        boolean fixed = flags.contains(DamageFlag.FIXED);
        boolean percentMaxHealth = flags.contains(DamageFlag.PERCENT_MAX_HEALTH);
        boolean skipMitigation = fixed || percentMaxHealth;

        double amount;
        if (percentMaxHealth) {
            amount = Math.max(0.0D, input.maxHealth()) * entry.rawDamage() / 100.0D;
        } else {
            amount = entry.rawDamage();
        }
        requireFinite(amount, "base damage", entry.channelId());

        if (!skipMitigation && !flags.contains(DamageFlag.IGNORE_HITZONE)) {
            int hitzonePercent = input.hitzonePercents().getOrDefault(entry.channelId(), 100);
            amount *= hitzonePercent / 100.0D;
        }
        requireFinite(amount, "hitzone step", entry.channelId());
        double afterHitzone = amount;

        if (!skipMitigation) {
            if (definition.kind() == DamageChannelKind.PHYSICAL) {
                if (!flags.contains(DamageFlag.IGNORE_DEFENSE)) {
                    amount *= physicalMultiplier;
                }
            } else if (!flags.contains(DamageFlag.IGNORE_RESISTANCE)) {
                ResourceLocation elementId = entry.effectiveElementId();
                if (elementId != null) {
                    Double multiplier = resistanceMultipliers.get(elementId);
                    if (multiplier == null) {
                        double baseResistance = input.baseStatValues().getOrDefault(elementId, 0.0D);
                        double effectiveResistance = DefenseMath.clampResistance(
                                ModifierChain.applyForKey(baseResistance, input.statModifiers(), elementId));
                        multiplier = DefenseMath.resistanceMultiplier(effectiveResistance);
                        resistanceMultipliers.put(elementId, multiplier);
                    }
                    amount *= multiplier;
                }
            }
        }
        requireFinite(amount, "defense/resistance step", entry.channelId());
        double afterDefense = definition.kind() == DamageChannelKind.PHYSICAL ? amount : afterHitzone;
        double afterResistance = definition.kind() == DamageChannelKind.ELEMENTAL ? amount : afterDefense;

        amount = ModifierChain.applyForChannel(amount, input.damageTakenModifiers(), definition.kind(),
                entry.channelId(), entry.effectiveElementId());
        requireFinite(amount, "damage modifier step", entry.channelId());
        amount = Math.max(0.0D, amount);
        double afterModifiers = amount;

        int finalDamage = roundFinalDamage(amount);
        return new ChannelDamageResult(entry.channelId(), afterHitzone, afterDefense, afterResistance,
                afterModifiers, finalDamage);
    }

    /**
     * 最终取整规则：{@code x<=0 -> 0}, 否则 {@code max(1, floor(x + 0.5))}, 饱和到 int 上限.
     *
     * @param remaining 取整前的通道数值
     * @return 最终整数伤害
     */
    public static int roundFinalDamage(double remaining) {
        if (remaining <= 0.0D) {
            return 0;
        }
        double rounded = Math.floor(remaining + 0.5D);
        if (rounded >= (double) Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max(1, (int) rounded);
    }

    /**
     * 饱和 int 加法.
     *
     * @param left  左值
     * @param right 右值
     * @return 饱和到 Integer.MAX_VALUE 的和
     */
    public static int saturatingAdd(int left, int right) {
        long sum = (long) left + (long) right;
        if (sum >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) sum;
    }

    private static void requireFinite(double value, String stage, ResourceLocation channelId) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("Damage calculation produced a non-finite value at "
                    + stage + " for channel " + channelId);
        }
    }
}