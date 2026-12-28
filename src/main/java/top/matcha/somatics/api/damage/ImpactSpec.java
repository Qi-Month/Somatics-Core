package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import top.matcha.somatics.api.stagger.ImpactTypeRegistry;

/**
 * 攻击方输出的冲击源参数.
 *
 * @param level        冲击等级
 * @param staggerTicks 硬直持续 tick, 必须 >= 0
 * @param knockback    硬直位移向量, 坐标必须有限
 * @param kind         已注册的冲击类型 id；旧三参构造缺省为物理冲击
 */
public record ImpactSpec(ImpactLevel level, int staggerTicks, Vec3 knockback, ResourceLocation kind) {

    public ImpactSpec {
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
    }

    /** 兼容旧三参构造：缺省物理冲击类型. */
    public ImpactSpec(ImpactLevel level, int staggerTicks, Vec3 knockback) {
        this(level, staggerTicks, knockback, ImpactTypeRegistry.PHYSICAL);
    }

    private static void requireFinite(Vec3 vec, String name) {
        if (!Double.isFinite(vec.x) || !Double.isFinite(vec.y) || !Double.isFinite(vec.z)) {
            throw new IllegalArgumentException(name + " coordinates must be finite: " + vec);
        }
    }
}