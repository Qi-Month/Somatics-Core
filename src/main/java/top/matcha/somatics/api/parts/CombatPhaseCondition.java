package top.matcha.somatics.api.parts;

import net.minecraft.world.entity.LivingEntity;

@FunctionalInterface
public interface CombatPhaseCondition {
	// 只读判断实体当前是否满足阶段进入或退出条件.
	boolean test(LivingEntity entity);
}