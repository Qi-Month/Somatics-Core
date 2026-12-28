package top.matcha.somatics.api.modifier;

import java.util.Collection;
import java.util.Objects;
import top.matcha.somatics.api.attribute.AttributeIds;

/**
 * 防御力与属性耐性的纯数学：修正器链结果夹取与减伤倍率.
 *
 * <p>物理通道倍率为 {@code 100 / (100 + D)}（D 为夹取后的有效防御力, 下限 0）;
 * 属性通道倍率为 {@code clamp((100 - R) / 100, 0, 2)}（R 为夹取后的有效耐性）.
 * 防御力链结束后夹到 [0, 9999], 耐性链结束后夹到 [-100, 100].</p>
 */
public final class DefenseMath {

    private DefenseMath() {
    }

    /**
     * 把防御力夹到属性允许范围 [0, 9999].
     *
     * @param value 原始防御力
     * @return 夹取后的防御力（非有限值返回 NaN 以外的调用方应保证有限）
     */
    public static double clampDefense(double value) {
        return Math.max(AttributeIds.DEFENSE_MIN, Math.min(AttributeIds.DEFENSE_MAX, value));
    }

    /**
     * 把属性耐性夹到属性允许范围 [-100, 100].
     *
     * @param value 原始耐性
     * @return 夹取后的耐性
     */
    public static double clampResistance(double value) {
        return Math.max(AttributeIds.RESISTANCE_MIN, Math.min(AttributeIds.RESISTANCE_MAX, value));
    }

    /**
     * 计算有效防御力：基础值叠加防御修正器链后夹到 [0, 9999].
     *
     * @param baseValue 防御属性值
     * @param modifiers 防御键（somatics_core:defense）下的修正器, 输入顺序即注册先后
     * @return 有效防御力
     */
    public static double effectiveDefense(double baseValue, Collection<ModifierEntry> modifiers) {
        Objects.requireNonNull(modifiers, "modifiers");
        return clampDefense(ModifierChain.apply(baseValue, modifiers));
    }

    /**
     * 计算有效属性耐性：基础值叠加该元素键下的修正器链后夹到 [-100, 100].
     *
     * @param baseValue 耐性基础值（内置元素取耐性属性值, 自定义元素为 0）
     * @param modifiers 元素键（elementId）下的修正器, 输入顺序即注册先后
     * @return 有效耐性
     */
    public static double effectiveResistance(double baseValue, Collection<ModifierEntry> modifiers) {
        Objects.requireNonNull(modifiers, "modifiers");
        return clampResistance(ModifierChain.apply(baseValue, modifiers));
    }

    /**
     * 物理通道防御倍率 {@code 100 / (100 + D)}.
     *
     * @param effectiveDefense 有效防御力（调用方通常来自 {@link #effectiveDefense}）
     * @return 防御倍率；D 为负时按 0 处理, 倍率为 1
     */
    public static double defenseMultiplier(double effectiveDefense) {
        double defense = Math.max(0.0D, effectiveDefense);
        return 100.0D / (100.0D + defense);
    }

    /**
     * 属性通道耐性倍率 {@code clamp((100 - R) / 100, 0, 2)}.
     *
     * @param effectiveResistance 有效属性耐性
     * @return 耐性倍率（0..2）
     */
    public static double resistanceMultiplier(double effectiveResistance) {
        double factor = (100.0D - effectiveResistance) / 100.0D;
        return Math.max(0.0D, Math.min(2.0D, factor));
    }
}