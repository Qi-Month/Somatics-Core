package top.matcha.somatics.common.damage;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.api.damage.DamagePacket;

/**
 * 运行期生命提交与部位事件伤害源解析.
 *
 * <p>部位耐久提交与生命提交都只在运行期非预览管线中被调用；纯 Java 自检不经过本类.</p>
 */
public final class DamageHealthApplier {

    private DamageHealthApplier() {
    }

    /**
     * 为部位破坏事件选择伤害源：原版来源保留原始 DamageSource, 其它来源使用内部已结算伤害源.
     *
     * @param level  服务端世界
     * @param packet 伤害包
     * @return 供部位事件读取的伤害源
     */
    public static DamageSource eventSource(ServerLevel level, DamagePacket packet) {
        if (packet.dedupeKey() instanceof DamageSource original) {
            return original;
        }
        return SomaticsDamageTypes.settledSource(level, packet.source(), packet.attacker());
    }

    /**
     * 把管线最终整数伤害交给原版生命流程, 返回实际掉血量.
     *
     * <p>使用内部已结算伤害类型, 保留原攻击者/直接实体；原版护甲等不再二次减免, 但原版生命阶段事件仍可取消,
     * 最终以 {@code healthBefore - healthAfter} 记录实际掉血.</p>
     *
     * @param target      受击宿主
     * @param finalDamage 管线最终整数伤害
     * @param packet      伤害包（提供直接实体与攻击者）
     * @return 实际生命损失, 非负
     */
    public static float applySettledDamage(LivingEntity target, int finalDamage, DamagePacket packet) {
        if (finalDamage <= 0 || !(target.level() instanceof ServerLevel level)) {
            return 0.0F;
        }
        DamageSource internal = SomaticsDamageTypes.settledSource(level, packet.source(), packet.attacker());
        float healthBefore = target.getHealth();
        target.hurt(internal, (float) finalDamage);
        float healthAfter = target.getHealth();
        return Math.max(0.0F, healthBefore - healthAfter);
    }
}