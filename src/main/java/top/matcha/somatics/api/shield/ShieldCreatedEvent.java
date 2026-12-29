package top.matcha.somatics.api.shield;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

public class ShieldCreatedEvent extends Event {

	private final UUID targetId;
	private final @Nullable LivingEntity target;
	private final ShieldSpec spec;

	public ShieldCreatedEvent(LivingEntity target, ShieldSpec spec) {
		this(Objects.requireNonNull(target, "target").getUUID(), target, spec);
	}

	public ShieldCreatedEvent(UUID targetId, @Nullable LivingEntity target, ShieldSpec spec) {
		this.targetId = Objects.requireNonNull(targetId, "targetId");
		this.target = target;
		this.spec = Objects.requireNonNull(spec, "spec");
	}

	public UUID getTargetId() {
		return targetId;
	}

	@Nullable
	// 持有护盾的实体；纯计算/无实体上下文触发时为 null.
	public LivingEntity getTarget() {
		return target;
	}

	public ShieldSpec getSpec() {
		return spec;
	}

	public net.minecraft.resources.ResourceLocation getSourceId() {
		return spec.sourceId();
	}
}