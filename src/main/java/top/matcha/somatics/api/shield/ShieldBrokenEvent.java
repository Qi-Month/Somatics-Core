package top.matcha.somatics.api.shield;

import lombok.Getter;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

public class ShieldBrokenEvent extends Event {
	@Getter
	private final UUID targetId;
	private final @Nullable LivingEntity target;
	@Getter
	private final DurabilityShieldSpec spec;
	@Getter
	private final double remainingBefore;
	private final DurabilityHitResult result;

	public ShieldBrokenEvent(
			LivingEntity target,
			DurabilityShieldSpec spec,
			double remainingBefore,
			DurabilityHitResult result
	) {
		this(Objects.requireNonNull(target, "target").getUUID(), target, spec, remainingBefore, result);
	}

	public ShieldBrokenEvent(
			UUID targetId,
			@Nullable LivingEntity target,
			DurabilityShieldSpec spec,
			double remainingBefore,
			DurabilityHitResult result
	) {
		this.targetId = Objects.requireNonNull(targetId, "targetId");
		this.target = target;
		this.spec = Objects.requireNonNull(spec, "spec");
		this.remainingBefore = remainingBefore;
		this.result = Objects.requireNonNull(result, "result");
		if (!result.broken()) {
			throw new IllegalArgumentException("ShieldBrokenEvent requires a broken DurabilityHitResult");
		}
	}

	@Nullable
	public LivingEntity getTarget() {
		return target;
	}

	public net.minecraft.resources.ResourceLocation getSourceId() {
		return spec.sourceId();
	}

	public DurabilityHitResult getHitResult() {
		return result;
	}
}