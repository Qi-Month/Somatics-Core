package top.matcha.somatics.api.shield;

import lombok.Getter;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

public class ShieldCreatedEvent extends Event {
	@Getter
	private final UUID targetId;
	@Getter
	private final @Nullable LivingEntity target;
	@Getter
	private final ShieldSpec spec;

	public ShieldCreatedEvent(LivingEntity target, ShieldSpec spec) {
		this(Objects.requireNonNull(target, "target").getUUID(), target, spec);
	}

	public ShieldCreatedEvent(UUID targetId, @Nullable LivingEntity target, ShieldSpec spec) {
		this.targetId = Objects.requireNonNull(targetId, "targetId");
		this.target = target;
		this.spec = Objects.requireNonNull(spec, "spec");
	}

	public net.minecraft.resources.ResourceLocation getSourceId() {
		return spec.sourceId();
	}
}