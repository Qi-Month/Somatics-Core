package top.matcha.somatics.api.shield;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import org.jetbrains.annotations.Nullable;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class ImmunityResolution {
	private final boolean invalidated;
	private final boolean projectileDeflected;
	private final @Nullable ProjectileDisposition projectileDisposition;

	public static final ImmunityResolution PASS = new ImmunityResolution(false, false, null);

	// 免伤屏障对一次命中的判定结果.
	public ImmunityResolution(boolean invalidated, boolean projectileDeflected, @Nullable ProjectileDisposition projectileDisposition) {
		if (!invalidated) {
			if (projectileDeflected || projectileDisposition != null) {
				throw new IllegalArgumentException("A passing immunity resolution must not deflect a projectile");
			}
		} else if (projectileDeflected == (projectileDisposition == null)) {
			throw new IllegalArgumentException("Deflected projectile resolution requires matching disposition");
		}

		this.invalidated = invalidated;
		this.projectileDeflected = projectileDeflected;
		this.projectileDisposition = projectileDisposition;
	}
}