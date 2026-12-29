package top.matcha.somatics.api.stagger;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.phys.Vec3;
import top.matcha.somatics.api.damage.ImpactLevel;
import top.matcha.somatics.api.damage.ImpactSpec;
import top.matcha.somatics.api.modifier.ModifierChain;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;

public class StaggerCalculator {

	public static final int MAX_SUPER_ARMOR = 5;

	public static final double MAX_RESISTANCE = 100.0D;

	private StaggerCalculator() {
	}

	// 计算一次冲击的最终硬直结果.
	public static StaggerResolution calculate(ImpactSpec impact, Collection<ModifierEntry> statModifiers) {
		Objects.requireNonNull(impact, "impact");
		Objects.requireNonNull(statModifiers, "statModifiers");
		ImpactTypeDefinition type = ImpactTypeRegistry.require(impact.kind());
		int armorLevel = effectiveSuperArmorLevel(statModifiers);
		double resistancePercent = effectiveResistancePercent(type, statModifiers);
		double factor = 1.0D - resistancePercent / MAX_RESISTANCE;
		ImpactLevel level = impact.level();
		int rawTicks = impact.staggerTicks();
		if (level.rank() <= armorLevel) {
			return new StaggerResolution(impact.kind(), type.priority(), level, rawTicks, 0, Vec3.ZERO,
					armorLevel, resistancePercent, true, false, false);
		}
		if (rawTicks == 0) {
			Vec3 scaled = impact.knockback().scale(factor);
			if (scaled.lengthSqr() <= 0.0D) {
				return new StaggerResolution(impact.kind(), type.priority(), level, rawTicks, 0, Vec3.ZERO,
						armorLevel, resistancePercent, false, resistancePercent >= MAX_RESISTANCE, false);
			}
			return new StaggerResolution(impact.kind(), type.priority(), level, rawTicks, 0, scaled,
					armorLevel, resistancePercent, false, false, false);
		}
		int finalTicks = (int) Math.floor(rawTicks * factor + 0.5D);
		if (finalTicks <= 0) {
			return new StaggerResolution(impact.kind(), type.priority(), level, rawTicks, 0, Vec3.ZERO,
					armorLevel, resistancePercent, false, true, false);
		}
		Vec3 scaled = impact.knockback().scale(factor);
		return new StaggerResolution(impact.kind(), type.priority(), level, rawTicks, finalTicks, scaled,
				armorLevel, resistancePercent, false, false, false);
	}

	// 计算霸体等级：基础 0 + 修正器链, 夹到 0..5 后四舍五入.
	public static int effectiveSuperArmorLevel(Collection<ModifierEntry> statModifiers) {
		Objects.requireNonNull(statModifiers, "statModifiers");
		double raw = ModifierChain.applyForKey(0.0D, statModifiers, ModifierKeys.SUPER_ARMOR_LEVEL);
		double clamped = Math.max(0.0D, Math.min(MAX_SUPER_ARMOR, raw));
		return (int) Math.floor(clamped + 0.5D);
	}

	// 计算总硬直抗性：通用键与类型专属键分别求值后相加, 夹到 0..100.
	public static double effectiveResistancePercent(ImpactTypeDefinition type, Collection<ModifierEntry> statModifiers) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(statModifiers, "statModifiers");
		double total = ModifierChain.applyForKey(0.0D, statModifiers, ModifierKeys.STAGGER_RESISTANCE);
		if (type.hasSpecificResistance() && !ModifierKeys.STAGGER_RESISTANCE.equals(type.resistanceKey())) {
			total += ModifierChain.applyForKey(0.0D, statModifiers, type.resistanceKey());
		}
		return Math.max(0.0D, Math.min(MAX_RESISTANCE, total));
	}

}