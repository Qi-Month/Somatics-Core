package top.matcha.somatics.api.shield;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.damage.AttackForm;
import top.matcha.somatics.api.damage.DamageCalculationInput;
import top.matcha.somatics.api.damage.DamageCalculationResult;
import top.matcha.somatics.api.damage.DamageCalculator;
import top.matcha.somatics.api.damage.DamageChannelEntry;
import top.matcha.somatics.api.damage.DamageFlag;
import top.matcha.somatics.api.damage.DamagePacket;

/**
 * 护盾子系统的纯 Java 判定与耐久计算, 不依赖实体, 世界或 Forge 运行期.
 *
 * <p>免伤屏障：整次受击是否无效由 {@link #resolveImmunity} 判定; 命中投射物时给出处置方式.
 * 免伤屏障没有耐久与肉质表, 语义上等价于全伤害肉质 0、属性吸收 0, 且不向本体传导冲击与异常积蓄.
 * 耐久护盾：{@link #calculateDurabilityDamage} 按护盾自身肉质表与宿主防御/耐性/受伤修正器,
 * 走标准数值流程算出护盾受击伤害；{@link #applyDurabilityDamage} 把伤害换算为护盾耐久池变化,
 * 不涉及本体. 所有计算都不修改传入的状态对象, 由账本或后续管线按结果提交.</p>
 */
public final class ShieldResolver {

    private ShieldResolver() {
    }

    /**
     * 判断本次命中是否完全绕过护盾防护：伤害包中所有通道都带 {@link DamageFlag#IGNORE_SHIELD}.
     *
     * <p>只要还有一个通道未带该标志, 免伤屏障仍按整击判定, 不做“部分通道无效”的拆分.</p>
     *
     * @param packet 伤害包
     * @return 全部通道都带 IGNORE_SHIELD 返回 true
     */
    public static boolean passesThroughShield(DamagePacket packet) {
        Objects.requireNonNull(packet, "packet");
        for (DamageChannelEntry entry : packet.channels()) {
            if (!entry.flags().contains(DamageFlag.IGNORE_SHIELD)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 计算免伤屏障对一次命中的判定结果.
     *
     * <p>规则：全部通道带 IGNORE_SHIELD 时放行; 否则按规格的 {@link ShieldFilter} 匹配, 匹配即整击无效.
     * 无效的投射物命中（{@link AttackForm#PROJECTILE}）同时返回弹射物处置方式; 其它形态不涉及弹射物.
     * 结果不修改护盾剩余时长与任何状态.</p>
     *
     * @param state  免伤屏障运行期快照
     * @param packet 伤害包
     * @return 判定结果
     */
    public static ImmunityResolution resolveImmunity(ImmunityShieldState state, DamagePacket packet) {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(packet, "packet");
        if (passesThroughShield(packet)) {
            return ImmunityResolution.PASS;
        }
        if (!state.spec().filter().matches(packet)) {
            return ImmunityResolution.PASS;
        }
        if (packet.attackForm() == AttackForm.PROJECTILE) {
            ProjectileDisposition disposition = state.spec().projectileDisposition();
            return new ImmunityResolution(true, true, disposition);
        }
        return new ImmunityResolution(true, false, null);
    }

    /**
     * 按标准数值流程计算一次命中对耐久护盾部位的伤害.
     *
     * <p>护盾作为独立受击部位：肉质/属性吸收使用 {@link DurabilityShieldSpec#hitzoneFor(ResourceLocation)}
     * （按条目 damageTypeTag 查询, 未配置默认 100）；防御力、属性耐性与受伤修正器沿用 {@code hostInput} 中宿主的当前值；
     * 固定伤害（FIXED）与百分比总血伤害（PERCENT_MAX_HEALTH）仍按标准流程跳过护盾肉质、防御与耐性, 但参与受伤修正；
     * 每通道最终整数取整, 各通道整数之和即本次命中对护盾的伤害值（可再交给 {@link #applyDurabilityDamage} 扣耐久）.
     * 本方法不修改宿主或护盾状态, 不计入本体部位耐久与血量.</p>
     *
     * @param packet    伤害包
     * @param hostInput 宿主数值快照（最大生命, 防御/耐性基础值与修正器, 受伤修正器；其肉质表会被护盾自身肉质表替换）
     * @param spec      耐久护盾规格（提供护盾肉质/属性吸收表）
     * @return 按护盾肉质计算出的各通道结果与最终总伤害（护盾受击值）
     */
    public static DamageCalculationResult calculateDurabilityDamage(DamagePacket packet,
                                                                    DamageCalculationInput hostInput,
                                                                    DurabilityShieldSpec spec) {
        Objects.requireNonNull(packet, "packet");
        Objects.requireNonNull(hostInput, "hostInput");
        Objects.requireNonNull(spec, "spec");
        Map<ResourceLocation, Integer> shieldHitzones = new LinkedHashMap<>();
        for (DamageChannelEntry entry : packet.channels()) {
            shieldHitzones.put(entry.channelId(), spec.hitzoneFor(entry.damageTypeTag()));
        }
        DamageCalculationInput shieldInput = new DamageCalculationInput(hostInput.maxHealth(),
                hostInput.baseStatValues(), hostInput.statModifiers(), shieldHitzones,
                hostInput.damageTakenModifiers());
        return DamageCalculator.calculate(packet, shieldInput);
    }

    /**
     * 计算一次命中对耐久护盾部位耐久的扣除.
     *
     * @param state  耐久护盾运行期快照（当前剩余耐久大于 0）
     * @param damage 本次命中对护盾的伤害, 有限且 >= 0
     * @return 扣血结果：实际扣除, 过量伤害, 剩余耐久与是否打碎
     * @throws IllegalArgumentException damage 非有限或为负, 或当前剩余耐久为 0（已无有效护盾）
     */
    public static DurabilityHitResult applyDurabilityDamage(DurabilityShieldState state, double damage) {
        Objects.requireNonNull(state, "state");
        if (!Double.isFinite(damage) || damage < 0.0D) {
            throw new IllegalArgumentException("Shield damage must be finite and >= 0, got " + damage);
        }
        double remainingBefore = state.remainingDurability();
        if (remainingBefore <= 0.0D) {
            throw new IllegalArgumentException("Shield " + state.sourceId() + " has no remaining durability");
        }
        double applied = Math.min(damage, remainingBefore);
        double remainingAfter = remainingBefore - applied;
        double overkill = damage - applied;
        boolean broken = remainingAfter <= 0.0D;
        if (broken) {
            remainingAfter = 0.0D;
        }
        return new DurabilityHitResult(applied, overkill, remainingAfter, broken);
    }
}