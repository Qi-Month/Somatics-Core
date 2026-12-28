package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.world.phys.Vec3;

/**
 * 攻击方输出的冲击源参数.
 *
 * @param level        冲击等级
 * @param staggerTicks 硬直持续 tick, 必须 >= 0
 * @param knockback    硬直位移向量, 坐标必须有限
 */
public record ImpactSpec(ImpactLevel level, int staggerTicks, Vec3 knockback) {

    public ImpactSpec {
        Objects.requireNonNull(level, "level");
        if (staggerTicks < 0) {
            throw new IllegalArgumentException("Impact staggerTicks must be >= 0, got " + staggerTicks);
        }
        Objects.requireNonNull(knockback, "knockback");
        requireFinite(knockback, "knockback");
    }

    private static void requireFinite(Vec3 vec, String name) {
        if (!Double.isFinite(vec.x) || !Double.isFinite(vec.y) || !Double.isFinite(vec.z)) {
            throw new IllegalArgumentException(name + " coordinates must be finite: " + vec);
        }
    }
}
