package top.matcha.somatics.common.damage;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.damage.DamageDedupeTable;
import top.matcha.somatics.api.damage.DamageEventPublisher;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class DamagePipelineRuntime {

	private static final DamageDedupeTable DEDUPE_TABLE = new DamageDedupeTable();
	private static final DamageEventPublisher PUBLISHER = (event) -> {
		MinecraftForge.EVENT_BUS.post(event);
	};

	private DamagePipelineRuntime() {
	}

	// 返回全局去重表.
	public static DamageDedupeTable dedupeTable() {
		return DEDUPE_TABLE;
	}

	// 返回把事件发布到 Forge 事件总线的发布器.
	public static DamageEventPublisher publisher() {
		return PUBLISHER;
	}

	@SubscribeEvent
	// 服务端 tick 末清空去重表.
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		DEDUPE_TABLE.clear();
	}

	@SubscribeEvent
	// 服务器停止时清空去重表.
	public static void onServerStopped(ServerStoppedEvent event) {
		DEDUPE_TABLE.clear();
	}
}