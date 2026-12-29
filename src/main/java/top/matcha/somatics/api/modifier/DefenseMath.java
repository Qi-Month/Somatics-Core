package top.matcha.somatics.api.modifier;

import java.util.Collection;
import java.util.Objects;
import top.matcha.somatics.api.attribute.AttributeIds;

public class DefenseMath {

	private DefenseMath() {
	}

	// 把防御力夹到属性允许范围 [0, 9999].
	public static double clampDefense(double value) {
		return Math.max(AttributeIds.DEFENSE_MIN, Math.min(AttributeIds.DEFENSE_MAX, value));
	}

	// 把属性耐性夹到属性允许范围 [-100, 100].
	public static double clampResistance(double value) {
		return Math.max(AttributeIds.RESISTANCE_MIN, Math.min(AttributeIds.RESISTANCE_MAX, value));
	}

	// 计算有效防御力：基础值叠加防御修正器链后夹到 [0, 9999].
	public static double effectiveDefense(double baseValue, Collection<ModifierEntry> modifiers) {
		Objects.requireNonNull(modifiers, "modifiers");
		return clampDefense(ModifierChain.apply(baseValue, modifiers));
	}

	// 计算有效属性耐性：基础值叠加该元素键下的修正器链后夹到 [-100, 100].
	public static double effectiveResistance(double baseValue, Collection<ModifierEntry> modifiers) {
		Objects.requireNonNull(modifiers, "modifiers");
		return clampResistance(ModifierChain.apply(baseValue, modifiers));
	}

	// 物理通道防御倍率 100 / (100 + D).
	public static double defenseMultiplier(double effectiveDefense) {
		double defense = Math.max(0.0D, effectiveDefense);
		return 100.0D / (100.0D + defense);
	}

	// 属性通道耐性倍率 clamp((100 - R) / 100, 0, 2).
	public static double resistanceMultiplier(double effectiveResistance) {
		double factor = (100.0D - effectiveResistance) / 100.0D;
		return Math.max(0.0D, Math.min(2.0D, factor));
	}
}