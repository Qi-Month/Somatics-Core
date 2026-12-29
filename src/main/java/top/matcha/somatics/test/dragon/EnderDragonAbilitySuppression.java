package top.matcha.somatics.test.dragon;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.parts.PartBrokenEvent;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class EnderDragonAbilitySuppression {
	private static final int FIREBALL_CLOUD_DURATION = 600;

	// 禁止实例化能力压制监听器
	private EnderDragonAbilitySuppression() {
	}

	// 按头部破坏阶段拦截龙息云生成
	@SubscribeEvent
	@SubscribeEvent
	// 拦截头部破坏期间生成的火球与龙息云
	public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
		if (event.getLevel().isClientSide()) {
			return;
		}
		Entity entity = event.getEntity();
		if (!(entity instanceof AreaEffectCloud cloud)) {
			return;
		}
		if (!(cloud.getOwner() instanceof EnderDragon dragon)) {
			return;
		}
		if (EnderDragonTestRules.shouldSuppressDirectBreathCloud(dragon)) {
			event.setCanceled(true);
			return;
		}
		if (EnderDragonTestRules.shouldSuppressFireballBreathCloud(dragon) && isFireballBreathCloud(cloud)) {
			event.setCanceled(true);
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
		if (!EnderDragonTestParts.HEAD.equals(event.getPart().getPartId())) {
			return;
		}
		boolean fullyBroken = event.isFullyBroken();
		for (Entity entity : level.getAllEntities()) {
			if (!(entity instanceof AreaEffectCloud cloud) || cloud.getOwner() != dragon) {
				continue;
			}
			if (fullyBroken || isFireballBreathCloud(cloud)) {
				cloud.discard();
			}
		}
	}

	// 判断龙息云是否由末影龙火球产生
	private static boolean isFireballBreathCloud(AreaEffectCloud cloud) {
		return cloud.getDuration() >= FIREBALL_CLOUD_DURATION
				&& cloud.getParticle() == ParticleTypes.DRAGON_BREATH;
	}

	// 判断实体是否为头部已毁且失去吐息能力的末影龙
	private static boolean isSuppressedOwner(@Nullable Entity owner) {
		return owner instanceof EnderDragon dragon && EnderDragonTestRules.isBreathDisabled(dragon);
	}
}