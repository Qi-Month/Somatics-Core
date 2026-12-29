package top.matcha.somatics.api.parts;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

@FunctionalInterface
public interface PartPositioner {

	// 解析部位碰撞箱包围盒.
	AABB[] resolve(LivingEntity host, float partialTick);
}