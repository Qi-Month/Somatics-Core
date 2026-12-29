package top.matcha.somatics.api.parts;

import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.damage.ResolutionContext;

@FunctionalInterface
public interface PartBreakCondition {
	// 实时判断该部位在当前状态下是否允许受到耐久伤害.
	boolean test(LivingEntity target, PartSnapshot part, @Nullable ResolutionContext context);
}