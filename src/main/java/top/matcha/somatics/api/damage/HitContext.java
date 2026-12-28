package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 攻击方提供的命中上下文, 用于表现与受击方位判定.
 *
 * @param hitPosition    命中点, 坐标必须有限
 * @param sourcePosition 伤害来源位置, 可为 null；非空时坐标必须有限
 * @param distance       命中距离, 有限且 >= 0
 * @param angle          命中角度, 必须有限
 */
public record HitContext(Vec3 hitPosition, @Nullable Vec3 sourcePosition, float distance, float angle) {

    public HitContext {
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
    }

    private static void requireFinite(Vec3 vec, String name) {
        if (!Double.isFinite(vec.x) || !Double.isFinite(vec.y) || !Double.isFinite(vec.z)) {
            throw new IllegalArgumentException(name + " coordinates must be finite: " + vec);
        }
    }
}
