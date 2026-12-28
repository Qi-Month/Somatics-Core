package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;

/**
 * 纯 Java 伤害计算内核的只读输入：受击目标的数值状态快照.
 *
 * <p>不持有实体或世界引用, 构造时防御性复制全部集合. 运行时由受击方适配层从实体属性,
 * 修正器账本与有效肉质表组装本对象. 护盾（免伤屏障与耐久护盾部位）不在此内核内处理,
 * 由 {@code top.matcha.somatics.api.shield} 子系统负责.</p>
 *
 * @param maxHealth             目标最大生命值, 有限；负值按 0 参与百分比总血计算
 * @param baseStatValues        防御/耐性基础值表：键为 {@code somatics_core:defense} 或元素 id（如 {@code somatics_core:fire}）；缺失按 0
 * @param statModifiers         目标的全部防御/耐性修正器（输入顺序即注册先后）
 * @param hitzonePercents       各通道的有效肉质/吸收百分比（键为通道 id, 0..100）；缺失按 100
 * @param damageTakenModifiers  目标的全部受伤修正器（输入顺序即注册先后）
 */
public record DamageCalculationInput(double maxHealth,
                                     Map<ResourceLocation, Double> baseStatValues,
                                     List<ModifierEntry> statModifiers,
                                     Map<ResourceLocation, Integer> hitzonePercents,
                                     List<ModifierEntry> damageTakenModifiers) {

    public DamageCalculationInput {
        if (!Double.isFinite(maxHealth)) {
            throw new IllegalArgumentException("maxHealth must be finite, got " + maxHealth);
        }
        Objects.requireNonNull(baseStatValues, "baseStatValues");
        Map<ResourceLocation, Double> baseCopy = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Double> stat : baseStatValues.entrySet()) {
            ResourceLocation key = Objects.requireNonNull(stat.getKey(), "baseStatValues key");
            Double baseValue = Objects.requireNonNull(stat.getValue(), "baseStatValues value for " + key);
            if (!Double.isFinite(baseValue)) {
                throw new IllegalArgumentException("Base stat value for " + key + " must be finite, got " + baseValue);
            }
            baseCopy.put(key, baseValue);
        }
        baseStatValues = Collections.unmodifiableMap(baseCopy);
        statModifiers = copyModifiers(statModifiers, "statModifiers");
        Objects.requireNonNull(hitzonePercents, "hitzonePercents");
        Map<ResourceLocation, Integer> hitzoneCopy = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Integer> hitzone : hitzonePercents.entrySet()) {
            ResourceLocation channelId = Objects.requireNonNull(hitzone.getKey(), "hitzonePercents key");
            Integer percent = Objects.requireNonNull(hitzone.getValue(), "hitzonePercents value for " + channelId);
            if (percent < 0 || percent > 100) {
                throw new IllegalArgumentException("Hitzone percent for " + channelId + " must be within 0..100, got " + percent);
            }
            hitzoneCopy.put(channelId, percent);
        }
        hitzonePercents = Collections.unmodifiableMap(hitzoneCopy);
        damageTakenModifiers = copyModifiers(damageTakenModifiers, "damageTakenModifiers");
    }

    private static List<ModifierEntry> copyModifiers(List<ModifierEntry> modifiers, String name) {
        Objects.requireNonNull(modifiers, name);
        List<ModifierEntry> copy = new ArrayList<>(modifiers.size());
        for (ModifierEntry modifier : modifiers) {
            copy.add(Objects.requireNonNull(modifier, name + " entry"));
        }
        return List.copyOf(copy);
    }

    /**
     * 构造不带任何修正器, 肉质均为默认 100 的基线输入.
     *
     * @param maxHealth 目标最大生命值
     * @param defense   防御力基础值
     * @return 基线输入
     */
    public static DamageCalculationInput baseline(double maxHealth, double defense) {
        Map<ResourceLocation, Double> baseStats = new LinkedHashMap<>();
        baseStats.put(ModifierKeys.DEFENSE, defense);
        return new DamageCalculationInput(maxHealth, baseStats, List.of(), Map.of(), List.of());
    }
}