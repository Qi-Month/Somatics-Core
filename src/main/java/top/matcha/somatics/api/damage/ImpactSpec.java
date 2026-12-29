package top.matcha.somatics.api.damage;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import top.matcha.somatics.api.stagger.ImpactTypeRegistry;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class ImpactSpec {
	private final ImpactLevel level;
	private final int staggerTicks;
	private final Vec3 knockback;
	private final ResourceLocation kind;

	// 攻击方输出的冲击源参数.
	public ImpactSpec(ImpactLevel level, int staggerTicks, Vec3 knockback, ResourceLocation kind) {
		Objects.requireNonNull(level, "level");
		if (staggerTicks < 0) {
			throw new IllegalArgumentException("Impact staggerTicks must be >= 0, got " + staggerTicks);
		}
		Objects.requireNonNull(knockback, "knockback");
		requireFinite(knockback, "knockback");
		Objects.requireNonNull(kind, "kind");
		if (!ImpactTypeRegistry.isRegistered(kind)) {
			throw new IllegalArgumentException("Unregistered impact type id '" + kind + "'");
		}

		this.level = level;
		this.staggerTicks = staggerTicks;
		this.knockback = knockback;
		this.kind = kind;
	}

	// 兼容旧三参构造：缺省物理冲击类型.
	public ImpactSpec(ImpactLevel level, int staggerTicks, Vec3 knockback) {
		this(level, staggerTicks, knockback, ImpactTypeRegistry.PHYSICAL);
	}

	private static void requireFinite(Vec3 vec, String name) {
		if (!Double.isFinite(vec.x) || !Double.isFinite(vec.y) || !Double.isFinite(vec.z)) {
			throw new IllegalArgumentException(name + " coordinates must be finite: " + vec);
		}
	}
}