package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.stagger.StaggerResolution;

public class DamageStaggerEvent extends Event {

	private final @Nullable ResolutionContext context;
	private final @Nullable LivingEntity directTarget;
	private final @Nullable ImpactSpec directImpact;
	private final @Nullable StaggerResolution directResolution;
	private final @Nullable ImpactLevel staggerLevel;
	private final @Nullable DamagePacket packet;

	public DamageStaggerEvent(ResolutionContext context) {
		this.context = Objects.requireNonNull(context, "context");
		this.directTarget = null;
		this.directImpact = null;
		this.directResolution = null;
		this.staggerLevel = context.staggerLevel();
		this.packet = context.originalPacket();
	}

	public DamageStaggerEvent(LivingEntity target, ImpactSpec impact, StaggerResolution resolution) {
		this.context = null;
		this.directTarget = Objects.requireNonNull(target, "target");
		this.directImpact = Objects.requireNonNull(impact, "impact");
		this.directResolution = Objects.requireNonNull(resolution, "resolution");
		this.staggerLevel = resolution.hardStagger() ? resolution.level() : null;
		this.packet = null;
	}

	// 管线命中时的分辨率上下文；直接 applyImpact 产生的通知为 null.
	public @Nullable ResolutionContext getContext() {
		return context;
	}

	public @Nullable LivingEntity getTarget() {
		return context != null ? context.target() : directTarget;
	}

	public @Nullable ImpactSpec getImpact() {
		return context != null && context.originalPacket().impact() != null ? context.originalPacket().impact() : directImpact;
	}

	public @Nullable DamagePacket getPacket() {
		return context != null ? context.originalPacket() : packet;
	}

	public @Nullable ImpactLevel getStaggerLevel() {
		return staggerLevel;
	}

	// 本次实际提交的硬直计算或改写结果；仅有展示等级覆盖时可能为 null.
	public @Nullable StaggerResolution getStaggerResolution() {
		return context != null ? context.staggerResolution() : directResolution;
	}
}