package top.matcha.somatics.test.dragon;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.parts.PartBrokenEvent;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class EnderDragonBreakBroadcaster {
	// 破坏播报半径（格）
	public static final double BROADCAST_RADIUS = 64.0D;

	// 禁止实例化破坏播报监听器
	private EnderDragonBreakBroadcaster() {
	}

	// 向末影龙附近玩家播报部位破坏
	@SubscribeEvent
	public static void onPartBroken(PartBrokenEvent event) {
		if (!(event.getHost() instanceof EnderDragon dragon)) {
			return;
		}
		if (!(dragon.level() instanceof ServerLevel level)) {
			return;
		}
		String message = messageFor(event);
		if (message == null) {
			return;
		}
		Component component = Component.literal("[Somatics Test] " + message).withStyle(ChatFormatting.YELLOW);
		double radiusSqr = BROADCAST_RADIUS * BROADCAST_RADIUS;
		for (ServerPlayer player : level.players()) {
			if (player.distanceToSqr(dragon) <= radiusSqr) {
				player.sendSystemMessage(component);
			}
		}
	}

	// 生成本次破坏对应的播报文本
	public static String messageFor(PartBrokenEvent event) {
		ResourceLocation partId = event.getPart().getPartId();
		if (EnderDragonTestParts.HEAD.equals(partId)) {
			if (event.isFullyBroken()) {
				return "末影龙头部被完全破坏了！（2/2）";
			}
			return "末影龙头部被破坏了！（1/2）";
		}
		if (EnderDragonTestParts.BODY.equals(partId)) {
			return "末影龙身体（胸口）被破坏了！";
		}
		if (EnderDragonTestParts.WING_LEFT.equals(partId) || EnderDragonTestParts.WING_RIGHT.equals(partId)) {
			return "末影龙双翼被破坏了！";
		}
		return null;
	}
}