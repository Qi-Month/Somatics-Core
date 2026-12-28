package top.matcha.somatics.common.parts;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;

/**
 * 挂载到 Forge 事件总线的部位运行期监听器.
 */
@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PartEvents {

	private PartEvents() {
	}

	/**
	 * 玩家开始追踪宿主时发送一次完整状态快照.
	 */
	@SubscribeEvent
	public static void onStartTracking(PlayerEvent.StartTracking event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		Entity target = event.getTarget();
		if (!(target instanceof LivingEntity host) || host.level().isClientSide) {
			return;
		}
		PartAttachment attachment = PartAttachments.getOrCreate(host);
		if (attachment != null) {
			attachment.sendSnapshotTo(player);
		}
	}

	/**
	 * 服务端宿主死亡时清空部位数据并停用全部碰撞箱.
	 */
	@SubscribeEvent
	public static void onLivingDeath(LivingDeathEvent event) {
		LivingEntity entity = event.getEntity();
		if (entity.level().isClientSide) {
			return;
		}
		PartAttachment attachment = PartAttachments.get(entity);
		if (attachment != null) {
			attachment.clearForDeath();
		}
	}
}