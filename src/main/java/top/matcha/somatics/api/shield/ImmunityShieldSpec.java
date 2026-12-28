package top.matcha.somatics.api.shield;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/**
 * 免伤屏障规格：匹配的整次受击无效, 无耐久池; 命中投射物时按处置方式处理弹射物.
 *
 * @param sourceId             来源 id
 * @param filter               命中匹配条件
 * @param durationTicks        持续时长：负数永久, 0 当前 tick 末到期, 正数 tick 数
 * @param projectileDisposition 命中投射物时对该弹射物的处置方式
 */
public record ImmunityShieldSpec(ResourceLocation sourceId,
                                 ShieldFilter filter,
                                 int durationTicks,
                                 ProjectileDisposition projectileDisposition) implements ShieldSpec {

    public ImmunityShieldSpec {
        Objects.requireNonNull(sourceId, "sourceId");
        Objects.requireNonNull(filter, "filter");
        Objects.requireNonNull(projectileDisposition, "projectileDisposition");
    }

    @Override
    public ShieldType type() {
        return ShieldType.IMMUNITY;
    }
}