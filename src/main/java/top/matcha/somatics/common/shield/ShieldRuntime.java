package top.matcha.somatics.common.shield;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.shield.ShieldExpiredEvent;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ShieldRuntime {

	private static final ShieldStore STORE = new ShieldStore();

	private ShieldRuntime() {
	}

	// 返回护盾账本.
	public static ShieldStore store() {
		return STORE;
	}

	@SubscribeEvent
	// 服务端 tick 结束时推进护盾到期计时.
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		for (ShieldStore.ExpiredShield expired : STORE.tick()) {
			MinecraftForge.EVENT_BUS.post(new ShieldExpiredEvent(expired.targetId(), expired.spec()));
		}
	}

	@SubscribeEvent
	// 宿主死亡时立即静默清空其护盾（不发布到期/打碎事件）.
	public static void onLivingDeath(LivingDeathEvent event) {
		LivingEntity entity = event.getEntity();
		if (entity.level().isClientSide) {
			return;
		}
		STORE.clearTarget(entity.getUUID());
	}

	@SubscribeEvent
	// 实体离开服务端世界时清除它的护盾, 避免失效护盾常驻.
	public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
		if (event.getLevel().isClientSide()) {
			return;
		}
		if (!(event.getEntity() instanceof LivingEntity)) {
			return;
		}
		LivingEntity living = (LivingEntity) event.getEntity();
		STORE.clearTarget(living.getUUID());
	}

	@SubscribeEvent
	// 服务器停止时清空全部护盾.
	public static void onServerStopped(ServerStoppedEvent event) {
		STORE.clearAll();
	}
}