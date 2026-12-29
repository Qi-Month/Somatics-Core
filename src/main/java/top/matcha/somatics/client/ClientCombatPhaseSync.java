package top.matcha.somatics.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.common.parts.CombatPhaseClientCache;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, value = Dist.CLIENT)
public class ClientCombatPhaseSync {
	private static final Map<Integer, ResourceLocation> PENDING = new HashMap<>();
	private static final java.util.Set<Integer> PENDING_CLEAR = new java.util.HashSet<>();

	// 网络包主线程处理：实体存在立即应用, 否则暂存.
	public static void receive(int entityId, @Nullable ResourceLocation phaseId) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level != null && level.getEntity(entityId) != null) {
			PENDING.remove(entityId);
			PENDING_CLEAR.remove(entityId);
			CombatPhaseClientCache.replace(entityId, phaseId);
			return;
		}
		if (phaseId == null) {
			PENDING.remove(entityId);
			PENDING_CLEAR.add(entityId);
		} else {
			PENDING_CLEAR.remove(entityId);
			PENDING.put(entityId, phaseId);
		}
	}

	@SubscribeEvent
	// 客户端 tick 末应用待处理阶段快照.
	public static void onClientTick(TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		Iterator<Map.Entry<Integer, ResourceLocation>> iterator = PENDING.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<Integer, ResourceLocation> entry = iterator.next();
			if (level.getEntity(entry.getKey()) != null) {
				CombatPhaseClientCache.replace(entry.getKey(), entry.getValue());
				iterator.remove();
			}
		}
		Iterator<Integer> clears = PENDING_CLEAR.iterator();
		while (clears.hasNext()) {
			int entityId = clears.next();
			if (level.getEntity(entityId) != null) {
				CombatPhaseClientCache.replace(entityId, null);
				clears.remove();
			}
		}
	}

	@SubscribeEvent
	// 退出服务器时清理客户端阶段缓存.
	public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
		PENDING.clear();
		PENDING_CLEAR.clear();
		CombatPhaseClientCache.clearAll();
	}

	@SubscribeEvent
	// 连接服务器时清理旧客户端阶段缓存.
	public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
		PENDING.clear();
		PENDING_CLEAR.clear();
		CombatPhaseClientCache.clearAll();
	}
}