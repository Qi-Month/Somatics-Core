package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

@Cancelable
public class DamageCalculatedEvent extends Event {

	private final ResolutionContext context;

	public DamageCalculatedEvent(ResolutionContext context) {
		this.context = Objects.requireNonNull(context, "context");
	}

	public ResolutionContext getContext() {
		return context;
	}

	public DamagePacket getPacket() {
		return context.originalPacket();
	}

	public int getFinalDamage(ResourceLocation channelId) {
		return context.channel(channelId).finalDamage();
	}

	// 改写通道最终整数伤害.
	public void setFinalDamage(ResourceLocation channelId, int finalDamage) {
		context.setFinalDamage(channelId, finalDamage);
	}

	public int getTotalFinalDamage() {
		return context.sumFinalDamage();
	}

	// 取消本次结算.
	public void cancel(String reason) {
		context.cancel(reason);
		setCanceled(true);
	}
}