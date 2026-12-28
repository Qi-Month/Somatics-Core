package top.matcha.somatics.api.stagger;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import top.matcha.somatics.api.damage.ImpactLevel;

/**
 * 单次冲击经类型、霸体与抗性计算后的不可变结果.
 */
public record StaggerResolution(ResourceLocation typeId, int typePriority, ImpactLevel level,
                                int rawTicks, int finalTicks, Vec3 knockback, int superArmorLevel,
                                double resistancePercent, boolean armorResisted, boolean resistanceNegated,
                                boolean overridden) {

    public StaggerResolution {
        Objects.requireNonNull(typeId, "typeId");
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(knockback, "knockback");
        if (rawTicks < 0) {
            throw new IllegalArgumentException("rawTicks must be >= 0, got " + rawTicks);
        }
        if (finalTicks < 0) {
            throw new IllegalArgumentException("finalTicks must be >= 0, got " + finalTicks);
        }
        if (!Double.isFinite(knockback.x) || !Double.isFinite(knockback.y) || !Double.isFinite(knockback.z)) {
            throw new IllegalArgumentException("knockback must be finite: " + knockback);
        }
        if (superArmorLevel < 0 || superArmorLevel > 5) {
            throw new IllegalArgumentException("superArmorLevel must be within 0..5, got " + superArmorLevel);
        }
        if (!Double.isFinite(resistancePercent) || resistancePercent < 0.0D || resistancePercent > 100.0D) {
            throw new IllegalArgumentException("resistancePercent must be finite and within 0..100, got " + resistancePercent);
        }
    }

    public boolean hardStagger() {
        return finalTicks > 0;
    }

    public boolean knockbackEffective() {
        return knockback.lengthSqr() > 0.0D;
    }

    public boolean applied() {
        return hardStagger() || knockbackEffective();
    }

    public boolean knockbackOnly() {
        return !hardStagger() && knockbackEffective();
    }

    /** 未被处理器改写时, 是否被霸体或抗性完全抵消. */
    public boolean resisted() {
        return !overridden && (armorResisted || resistanceNegated);
    }

    public StaggerResolution withLevel(ImpactLevel newLevel) {
        return new StaggerResolution(typeId, typePriority, newLevel, rawTicks, finalTicks, knockback,
                superArmorLevel, resistancePercent, armorResisted, resistanceNegated, true);
    }

    public StaggerResolution withFinalTicks(int newFinalTicks) {
        return new StaggerResolution(typeId, typePriority, level, rawTicks, newFinalTicks, knockback,
                superArmorLevel, resistancePercent, armorResisted, resistanceNegated, true);
    }

    public StaggerResolution withKnockback(Vec3 newKnockback) {
        return new StaggerResolution(typeId, typePriority, level, rawTicks, finalTicks, newKnockback,
                superArmorLevel, resistancePercent, armorResisted, resistanceNegated, true);
    }
}