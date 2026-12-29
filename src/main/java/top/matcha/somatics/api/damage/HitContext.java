package top.matcha.somatics.api.damage;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class HitContext {
	private final Vec3 hitPosition;
	private final @Nullable Vec3 sourcePosition;
	private final float distance;
	private final float angle;

	// 攻击方提供的命中上下文, 用于表现与受击方位判定.
	public HitContext(Vec3 hitPosition, @Nullable Vec3 sourcePosition, float distance, float angle) {
		Objects.requireNonNull(hitPosition, "hitPosition");
		requireFinite(hitPosition, "hitPosition");
		if (sourcePosition != null) {
			requireFinite(sourcePosition, "sourcePosition");
		}
		if (!Float.isFinite(distance) || distance < 0.0F) {
			throw new IllegalArgumentException("Hit distance must be finite and >= 0, got " + distance);
		}
		if (!Float.isFinite(angle)) {
			throw new IllegalArgumentException("Hit angle must be finite, got " + angle);
		}

		this.hitPosition = hitPosition;
		this.sourcePosition = sourcePosition;
		this.distance = distance;
		this.angle = angle;
	}

	private static void requireFinite(Vec3 vec, String name) {
		if (!Double.isFinite(vec.x) || !Double.isFinite(vec.y) || !Double.isFinite(vec.z)) {
			throw new IllegalArgumentException(name + " coordinates must be finite: " + vec);
		}
	}
}