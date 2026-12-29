package top.matcha.somatics.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.common.playerstate.PlayerStateValueClientCache;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, value = Dist.CLIENT)
public class ClientPlayerStateValueSync {
	private static final Map<Integer, CompoundTag> PENDING = new HashMap<>();

	// 网络包主线程处理：玩家已存在立即替换, 否则等待客户端 tick.
	public static void receive(int entityId, CompoundTag data) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level != null && level.getEntity(entityId) instanceof Player) {
			PENDING.remove(entityId);
			PlayerStateValueClientCache.replace(entityId, data);
			return;
		}
		PENDING.put(entityId, data);
	}

	@SubscribeEvent
	// 客户端 tick 末刷新尚未匹配实体的玩家状态值快照.
	public static void onClientTick(TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || PENDING.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<Integer, CompoundTag>> iterator = PENDING.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<Integer, CompoundTag> entry = iterator.next();
			if (level.getEntity(entry.getKey()) instanceof Player) {
				PlayerStateValueClientCache.replace(entry.getKey(), entry.getValue());
				iterator.remove();
			}
		}
	}

	@SubscribeEvent
	// 退出服务器时清理客户端玩家状态值缓存.
	public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
		PENDING.clear();
		PlayerStateValueClientCache.clearAll();
	}

	@SubscribeEvent
	// 连接服务器时清理旧客户端玩家状态值缓存.
	public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
		PENDING.clear();
		PlayerStateValueClientCache.clearAll();
	}
}