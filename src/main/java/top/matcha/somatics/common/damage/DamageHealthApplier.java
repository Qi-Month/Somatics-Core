package top.matcha.somatics.common.damage;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.api.damage.DamagePacket;

public class DamageHealthApplier {

	private DamageHealthApplier() {
	}

	// 为部位破坏事件选择伤害源：原版来源保留原始 DamageSource, 其它来源使用…
	public static DamageSource eventSource(ServerLevel level, DamagePacket packet) {
		if (packet.dedupeKey() instanceof DamageSource original) {
			return original;
		}
		return SomaticsDamageTypes.settledSource(level, packet.source(), packet.attacker());
	}

	// 把管线最终整数伤害交给原版生命流程, 返回实际掉血量.
	public static float applySettledDamage(LivingEntity target, int finalDamage, DamagePacket packet) {
		if (finalDamage <= 0 || !(target.level() instanceof ServerLevel level)) {
			return 0.0F;
		}
		DamageSource internal = SomaticsDamageTypes.settledSource(level, packet.source(), packet.attacker());
		float healthBefore = target.getHealth();
		target.hurt(internal, (float) finalDamage);
		float healthAfter = target.getHealth();
		return Math.max(0.0F, healthBefore - healthAfter);
	}
}