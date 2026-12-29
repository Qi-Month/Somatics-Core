package top.matcha.somatics.api.shield;

import lombok.Getter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.damage.DamagePacket;

import java.util.Objects;
import java.util.UUID;

@Getter
public class ShieldRicochetEvent extends Event {
	private final UUID targetId;
	private final @Nullable LivingEntity target;
	private final ImmunityShieldSpec spec;
	private final DamagePacket packet;
	private final ProjectileDisposition disposition;

	public ShieldRicochetEvent(
			LivingEntity target,
			ImmunityShieldSpec spec,
			DamagePacket packet,
			ProjectileDisposition disposition
	) {
		this(Objects.requireNonNull(target, "target").getUUID(), target, spec, packet, disposition);
	}

	public ShieldRicochetEvent(
			UUID targetId,
			@Nullable LivingEntity target,
			ImmunityShieldSpec spec,
			DamagePacket packet,
			ProjectileDisposition disposition
	) {
		this.targetId = Objects.requireNonNull(targetId, "targetId");
		this.target = target;
		this.spec = Objects.requireNonNull(spec, "spec");
		this.packet = Objects.requireNonNull(packet, "packet");
		this.disposition = Objects.requireNonNull(disposition, "disposition");
	}

	public ResourceLocation getSourceId() {
		return spec.sourceId();
	}
}