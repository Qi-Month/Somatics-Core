package top.matcha.somatics.api.shield;

import org.jetbrains.annotations.Nullable;

/**
 * 免伤屏障对一次命中的判定结果.
 *
 * @param invalidated          是否整击无效（伤害, 冲击, 异常积蓄与部位/本体耐久均不生效）
 * @param projectileDeflected  是否命中投射物并按处置方式拦截弹射物
 * @param projectileDisposition 拦截投射物时的处置方式; 非投射物命中或未生效时为 null
 */
public record ImmunityResolution(boolean invalidated,
                                 boolean projectileDeflected,
                                 @Nullable ProjectileDisposition projectileDisposition) {

    /** 未拦截: 命中按正常流程继续. */
    public static final ImmunityResolution PASS = new ImmunityResolution(false, false, null);

    public ImmunityResolution {
        if (!invalidated) {
            if (projectileDeflected || projectileDisposition != null) {
                throw new IllegalArgumentException("A passing immunity resolution must not deflect a projectile");
            }
        } else if (projectileDeflected != (projectileDisposition != null)) {
            throw new IllegalArgumentException("Deflected projectile resolution requires matching disposition");
        }
    }
}