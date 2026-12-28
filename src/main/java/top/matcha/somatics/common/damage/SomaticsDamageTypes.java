package top.matcha.somatics.common.damage;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;

/**
 * 本库内部伤害类型：只用于把管线已结算的最终伤害交给原版生命扣除流程.
 *
 * <p>{@code somatics_core:settled_damage} 由数据包注册, 标签绕过原版护甲/盾牌/无敌/冷却/效果/抗性/附魔,
 * 避免本库减伤之后再次被原版减免；死亡, 仇恨与原版生命阶段事件仍由原版流程负责.</p>
 */
public final class SomaticsDamageTypes {

    /** 内部已结算伤害类型 id. */
    public static final ResourceLocation SETTLED_DAMAGE_ID =
            ResourceLocation.fromNamespaceAndPath(SomaticsCore.MODID, "settled_damage");
    /** 内部已结算伤害类型 key. */
    public static final ResourceKey<DamageType> SETTLED_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, SETTLED_DAMAGE_ID);

    private SomaticsDamageTypes() {
    }

    /**
     * 判断伤害来源是否为本库内部已结算伤害类型.
     *
     * @param source 伤害来源
     * @return 是内部伤害类型返回 true
     */
    public static boolean isSettledDamage(DamageSource source) {
        return source != null && source.is(SETTLED_DAMAGE);
    }

    /**
     * 构造保留直接实体与攻击者的内部已结算伤害源.
     *
     * @param level   服务端世界（用于读取伤害类型注册表）
     * @param direct  直接实体, 可为 null
     * @param causing 攻击者/来源实体, 可为 null
     * @return 内部伤害源
     */
    public static DamageSource settledSource(ServerLevel level, @Nullable Entity direct, @Nullable Entity causing) {
        Holder<DamageType> holder = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(SETTLED_DAMAGE);
        return new DamageSource(holder, direct, causing);
    }
}