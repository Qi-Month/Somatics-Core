package top.matcha.somatics.test.dragon;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.AABB;
import top.matcha.somatics.api.parts.PartQueryApi;
import top.matcha.somatics.api.parts.PartSnapshot;

public class EnderDragonTestRules {
	public static final float WING_BROKEN_FLIGHT_THRUST_MULTIPLIER = 0.5F;
	private static final int FIREBALL_HARM_AMPLIFIER = 1;
	private static final double FIREBALL_HARM_PROXIMITY = 0.5D;

	// 判断双翼是否已完全破坏
	public static boolean areWingsBroken(EnderDragon dragon) {

	}

	// 判断双翼是否已完全破坏
	public static boolean areWingsBroken(EnderDragon dragon) {
		return isPartBroken(dragon, EnderDragonTestParts.WING_LEFT);
	}

	// 判断头部是否已经两阶段破坏
	public static boolean isHeadBrokenOnce(EnderDragon dragon) {
		return PartQueryApi.getState(dragon, EnderDragonTestParts.HEAD).map(snapshot -> {
			return snapshot.stageIndex() >= 1;
		}).orElse(false);
	}

	// 判断头部是否已经完全破坏
	public static boolean isHeadFullyBroken(EnderDragon dragon) {
		return isPartBroken(dragon, EnderDragonTestParts.HEAD);
	}

	// 判断火球是否应失去龙息云
	public static boolean shouldSuppressFireballBreathCloud(EnderDragon dragon) {
		return isHeadBrokenOnce(dragon);
	}

	// 判断直接吐息是否应被禁用
	public static boolean shouldSuppressDirectBreathCloud(EnderDragon dragon) {
		return isHeadFullyBroken(dragon);
	}

	// 取得当前飞行推进力倍率
	public static float flightThrustMultiplier(EnderDragon dragon) {
		if (areWingsBroken(dragon)) {
			return WING_BROKEN_FLIGHT_THRUST_MULTIPLIER;
		}
		return 1.0F;
	}

	// 对火球范围内活体施加一次瞬时伤害
	public static void applyFireballExplosionDamage(AreaEffectCloud cloud) {
		if (cloud.level().isClientSide()) {
			return;
		}
		double radius = cloud.getRadius();
		AABB area = new AABB(cloud.getX() - radius, cloud.getY(), cloud.getZ() - radius,
				cloud.getX() + radius, cloud.getY() + 0.5D, cloud.getZ() + radius);
		for (LivingEntity target : cloud.level().getEntitiesOfClass(LivingEntity.class, area)) {
			if (!target.isAffectedByPotions()) {
				continue;
			}
			double offsetX = target.getX() - cloud.getX();
			double offsetZ = target.getZ() - cloud.getZ();
			if (offsetX * offsetX + offsetZ * offsetZ > radius * radius) {
				continue;
			}
			LivingEntity owner = cloud.getOwner();
			MobEffects.HARM.applyInstantenousEffect(cloud, owner, target, FIREBALL_HARM_AMPLIFIER,
					FIREBALL_HARM_PROXIMITY);
		}
	}

	// 查询指定测试部位是否完全破坏
	private static boolean isPartBroken(EnderDragon dragon, ResourceLocation partId) {
		return PartQueryApi.getState(dragon, partId).map(PartSnapshot::broken).orElse(false);
	}
}