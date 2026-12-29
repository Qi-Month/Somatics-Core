package top.matcha.somatics.api.shield;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

@FunctionalInterface
public interface ShieldPositioner {

	// 解析护盾碰撞箱包围盒.
	AABB[] resolve(LivingEntity host, float partialTick);
}