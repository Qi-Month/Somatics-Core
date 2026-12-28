package top.matcha.somatics.api.damage;

import net.minecraft.resources.ResourceLocation;

/**
 * 回执 flags 中使用的表现/结果标志 id（somatics_core 命名空间）.
 */
public final class DamageResultFlags {

    /** 命中与护盾发生交互（免伤屏障生效或命中耐久护盾）. */
    public static final ResourceLocation SHIELDED = id("shielded");
    /** 弹刀（DEFLECTION 阶段）或投射物被弹开拦截. */
    public static final ResourceLocation DEFLECTED = id("deflected");
    /** 本次本体最终伤害为 0. */
    public static final ResourceLocation ZERO_DAMAGE = id("zero_damage");
    /** 本次命中打碎了耐久护盾. */
    public static final ResourceLocation SHIELD_BROKEN = id("shield_broken");
    /** 全部通道带 IGNORE_SHIELD 而透传护盾. */
    public static final ResourceLocation SHIELD_BYPASSED = id("shield_bypassed");
    /** 本次提交因重复被丢弃. */
    public static final ResourceLocation DUPLICATE = id("duplicate");
    /** 本次提交被可取消事件取消. */
    public static final ResourceLocation CANCELLED = id("cancelled");
    /** 目标不可用. */
    public static final ResourceLocation TARGET_UNAVAILABLE = id("target_unavailable");
    /** 本次冲击硬直被霸体或硬直抗性完全抵消. */
    public static final ResourceLocation STAGGER_RESISTED = id("stagger_resisted");
    /** 本次冲击只施加击退冲量, 未产生硬直条目. */
    public static final ResourceLocation KNOCKBACK_ONLY = id("knockback_only");

    private DamageResultFlags() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("somatics_core", path);
    }
}