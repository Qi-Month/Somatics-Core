package top.matcha.somatics.api.damage;

import java.util.Objects;
import java.util.UUID;
import net.minecraftforge.eventbus.api.Event;

public class DamageResolvedEvent extends Event {

	private final UUID targetId;
	private final HitReceipt receipt;

	public DamageResolvedEvent(UUID targetId, HitReceipt receipt) {
		this.targetId = Objects.requireNonNull(targetId, "targetId");
		this.receipt = Objects.requireNonNull(receipt, "receipt");
	}

	public UUID getTargetId() {
		return targetId;
	}

	public HitReceipt getReceipt() {
		return receipt;
	}
}