package top.matcha.somatics.test.dragon;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.projectile.DragonFireball;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.parts.PartBrokenEvent;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class EnderDragonAbilitySuppression {

	// 禁止实例化能力压制监听器
	private EnderDragonAbilitySuppression() {
	}

		@SubscribeEvent
	// 拦截头部破坏期间生成的火球与龙息云
	public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
		if (event.getLevel().isClientSide()) {
			return;
		}
		Entity entity = event.getEntity();
		if (entity instanceof DragonFireball fireball) {
			if (isSuppressedOwner(fireball.getOwner())) {
				event.setCanceled(true);
			}
			return;
		}
		if (entity instanceof AreaEffectCloud cloud) {
			if (isSuppressedOwner(cloud.getOwner())) {
				event.setCanceled(true);
			}
		}
	}

		@SubscribeEvent
	// 清除头部完全破坏时已存在的火球与龙息云
	public static void onPartBroken(PartBrokenEvent event) {
		if (!(event.getHost() instanceof EnderDragon dragon)) {
			return;
		}
		if (!(dragon.level() instanceof ServerLevel level)) {
			return;
		}
		if (!EnderDragonTestParts.HEAD.equals(event.getPart().getPartId()) || !event.isFullyBroken()) {
			return;
		}
		for (Entity entity : level.getAllEntities()) {
			if (entity instanceof DragonFireball fireball && fireball.getOwner() == dragon) {
				fireball.discard();
			} else if (entity instanceof AreaEffectCloud cloud && cloud.getOwner() == dragon) {
				cloud.discard();
			}
		}
	}

		// 判断实体是否为头部已毁且失去吐息能力的末影龙
		private static boolean isSuppressedOwner(@Nullable Entity owner) {
		return owner instanceof EnderDragon dragon && EnderDragonTestRules.isBreathDisabled(dragon);
	}
}