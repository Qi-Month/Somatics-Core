package top.matcha.somatics.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.counter.CombatCounterState;
import top.matcha.somatics.common.counter.CombatCounterClientCache;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, value = Dist.CLIENT)
public class ClientCombatCounterSync {
	private static final Map<Integer, List<CombatCounterState>> PENDING = new HashMap<>();

	private ClientCombatCounterSync() {
	}

	// 网络包主线程处理：实体已存在立即替换, 否则等待客户端 tick.
	public static void receive(int entityId, List<CombatCounterState> states) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level != null && level.getEntity(entityId) instanceof LivingEntity) {
			PENDING.remove(entityId);
			CombatCounterClientCache.replace(entityId, states);
			return;
		}
		PENDING.put(entityId, states);
	}

	@SubscribeEvent
	// 客户端 tick 末刷新待处理同步并本地推算衰减显示.
	public static void onClientTick(TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		if (!PENDING.isEmpty()) {
			Iterator<Map.Entry<Integer, List<CombatCounterState>>> iterator = PENDING.entrySet().iterator();
			while (iterator.hasNext()) {
				Map.Entry<Integer, List<CombatCounterState>> entry = iterator.next();
				if (level.getEntity(entry.getKey()) instanceof LivingEntity) {
					CombatCounterClientCache.replace(entry.getKey(), entry.getValue());
					iterator.remove();
				} else if (entry.getValue().isEmpty()) {
					iterator.remove();
				}
			}
		}
		for (Integer entityId : CombatCounterClientCache.trackedEntityIds()) {
			if (level.getEntity(entityId) == null) {
				CombatCounterClientCache.removeEntity(entityId);
			}
		}
		CombatCounterClientCache.tickCountdown();
	}

	@SubscribeEvent
	// 退出服务器时清理客户端计数器缓存.
	public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
		PENDING.clear();
		CombatCounterClientCache.clearAll();
	}

	@SubscribeEvent
	// 连接服务器时清理旧客户端计数器缓存.
	public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
		PENDING.clear();
		CombatCounterClientCache.clearAll();
	}
}