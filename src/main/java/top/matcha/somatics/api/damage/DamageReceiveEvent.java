package top.matcha.somatics.api.damage;

import java.util.Objects;
import java.util.UUID;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

@Cancelable
public class DamageReceiveEvent extends Event {

	private final ResolutionContext context;

	public DamageReceiveEvent(ResolutionContext context) {
		this.context = Objects.requireNonNull(context, "context");
	}

	public ResolutionContext getContext() {
		return context;
	}

	public DamagePacket getPacket() {
		return context.originalPacket();
	}

	public UUID getTargetId() {
		return context.targetId();
	}

	// 取消本次结算.
	public void cancel(String reason) {
		context.cancel(reason);
		setCanceled(true);
	}
}