package top.matcha.somatics.test.dragon;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import top.matcha.somatics.api.parts.PartQueryApi;
import top.matcha.somatics.api.parts.PartSnapshot;

public class EnderDragonTestRules {
	// 双翼破坏后的飞行推进力倍率
	public static final float WING_BROKEN_FLIGHT_THRUST_MULTIPLIER = 0.5F;

	// 禁止实例化末影龙规则查询
	private EnderDragonTestRules() {
	}

	// 判断双翼是否已完全破坏
	public static boolean areWingsBroken(EnderDragon dragon) {
		return isPartBroken(dragon, EnderDragonTestParts.WING_LEFT);
	}

	// 判断头部是否已经两阶段破坏
	public static boolean isHeadFullyBroken(EnderDragon dragon) {
		return isPartBroken(dragon, EnderDragonTestParts.HEAD);
	}

	// 判断头部破坏后是否禁用吐息
	public static boolean isBreathDisabled(EnderDragon dragon) {
		return isHeadFullyBroken(dragon);
	}

	// 取得当前飞行推进力倍率
	public static float flightThrustMultiplier(EnderDragon dragon) {
		if (areWingsBroken(dragon)) {
			return WING_BROKEN_FLIGHT_THRUST_MULTIPLIER;
		}
		return 1.0F;
	}

	// 查询指定测试部位是否完全破坏
	private static boolean isPartBroken(EnderDragon dragon, ResourceLocation partId) {
		return PartQueryApi.getState(dragon, partId).map(PartSnapshot::broken).orElse(false);
	}
}