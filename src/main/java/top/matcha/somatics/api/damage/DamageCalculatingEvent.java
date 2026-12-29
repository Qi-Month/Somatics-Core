package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

@Cancelable
public class DamageCalculatingEvent extends Event {

	private final ResolutionContext context;

	public DamageCalculatingEvent(ResolutionContext context) {
		this.context = Objects.requireNonNull(context, "context");
	}

	public ResolutionContext getContext() {
		return context;
	}

	public DamagePacket getPacket() {
		return context.originalPacket();
	}

	public float getRawDamage(ResourceLocation channelId) {
		return context.channel(channelId).rawDamage();
	}

	// 改写通道原始伤害.
	public void setRawDamage(ResourceLocation channelId, float rawDamage) {
		context.channel(channelId).setRawDamage(rawDamage);
	}

	public void addFlag(ResourceLocation channelId, DamageFlag flag) {
		context.channel(channelId).addFlag(flag);
	}

	public void removeFlag(ResourceLocation channelId, DamageFlag flag) {
		context.channel(channelId).removeFlag(flag);
	}

	// 取消本次结算.
	public void cancel(String reason) {
		context.cancel(reason);
		setCanceled(true);
	}
}