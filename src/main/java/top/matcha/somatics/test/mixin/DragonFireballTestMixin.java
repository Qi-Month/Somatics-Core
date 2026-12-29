package top.matcha.somatics.test.mixin;

import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.projectile.DragonFireball;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import top.matcha.somatics.test.dragon.EnderDragonTestRules;

@Mixin(DragonFireball.class)
public abstract class DragonFireballTestMixin {

	// 头部破坏后取消火球龙息云但保留爆炸伤害
	@Redirect(method = "onHit", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private boolean somatics$testSuppressFireballBreathCloud(Level level, Entity entity) {
		if (entity instanceof AreaEffectCloud cloud) {
			if (cloud.getOwner() instanceof EnderDragon dragon
					&& EnderDragonTestRules.shouldSuppressFireballBreathCloud(dragon)) {
				EnderDragonTestRules.applyFireballExplosionDamage(cloud);
				return false;
			}
		}
		return level.addFreshEntity(entity);
	}
}