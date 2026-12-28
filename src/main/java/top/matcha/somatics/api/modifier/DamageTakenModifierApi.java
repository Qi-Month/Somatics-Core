package top.matcha.somatics.api.modifier;

import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.api.damage.DamageChannelDefinition;
import top.matcha.somatics.api.damage.DamageChannelEntry;
import top.matcha.somatics.api.damage.DamageChannelRegistry;
import top.matcha.somatics.common.modifier.ModifierRuntime;

/**
 * 受伤侧数值修正器 API（减伤/增伤/睡眠首击倍率等）.
 *
 * <p>修正器按目标与服务端 tick 存储, 仅在受击结算的受伤修正步骤参与. 键可为目标通用键
 * （{@code somatics_core:all_damage}、{@code somatics_core:physical_damage}、
 * {@code somatics_core:elemental_damage}）、通道 id 或条目的有效 elementId.
 * 一个通道关联的所有匹配修正器合并后按 priority 升序、同级按注册先后执行, 每条只应用一次,
 * 链结束后对结果取 {@code max(0, x)}.</p>
 */
public final class DamageTakenModifierApi {

    private DamageTakenModifierApi() {
    }

    /**
     * 添加一条默认优先级（0）的受伤修正器.
     *
     * @param sourceId      来源 id
     * @param target        目标实体（服务端）
     * @param key           受伤修正键
     * @param operation     运算方式
     * @param value         运算数值, 必须有限
     * @param durationTicks 持续时长：负数永久, 0 当前 tick 末到期, 正数 tick 数
     */
    public static void add(ResourceLocation sourceId, LivingEntity target, ResourceLocation key,
                           ModifierOperation operation, double value, int durationTicks) {
        add(sourceId, target, key, operation, value, 0, durationTicks);
    }

    /**
     * 添加一条带优先级的受伤修正器；同 (目标, 键, 来源) 已存在时覆盖并重置时长.
     *
     * @param sourceId      来源 id
     * @param target        目标实体（服务端）
     * @param key           受伤修正键
     * @param operation     运算方式
     * @param value         运算数值, 必须有限
     * @param priority      执行优先级, 数值越小越先执行
     * @param durationTicks 持续时长：负数永久, 0 当前 tick 末到期, 正数 tick 数
     */
    public static void add(ResourceLocation sourceId, LivingEntity target, ResourceLocation key,
                           ModifierOperation operation, double value, int priority, int durationTicks) {
        requireServerTarget(target);
        ModifierEntry entry = new ModifierEntry(sourceId, key, operation, value, priority, durationTicks);
        ModifierRuntime.damageTakenStore().add(target.getUUID(), entry);
    }

    /**
     * 移除指定目标、键与来源的受伤修正器.
     *
     * @param sourceId 来源 id
     * @param target   目标实体（服务端）
     * @param key      受伤修正键
     * @return 确实移除返回 true
     */
    public static boolean remove(ResourceLocation sourceId, LivingEntity target, ResourceLocation key) {
        requireServerTarget(target);
        Objects.requireNonNull(sourceId, "sourceId");
        Objects.requireNonNull(key, "key");
        return ModifierRuntime.damageTakenStore().remove(target.getUUID(), key, sourceId);
    }

    /**
     * 返回目标全部受伤修正器的不可变快照（注册先后）, 供计算器按通道匹配.
     *
     * @param target 目标实体（服务端）
     * @return 修正器列表
     */
    public static List<ModifierEntry> getModifiers(LivingEntity target) {
        requireServerTarget(target);
        return ModifierRuntime.damageTakenStore().getModifiers(target.getUUID());
    }

    /**
     * 返回目标在指定键下的受伤修正器不可变快照（注册先后）.
     *
     * @param target 目标实体（服务端）
     * @param key    受伤修正键
     * @return 修正器列表
     */
    public static List<ModifierEntry> getModifiers(LivingEntity target, ResourceLocation key) {
        requireServerTarget(target);
        Objects.requireNonNull(key, "key");
        return ModifierRuntime.damageTakenStore().getModifiers(target.getUUID(), key);
    }

    /**
     * 对某个通道条目的数值应用匹配的受伤修正器链（纯查询, 不修改任何状态）.
     *
     * @param target 目标实体（服务端）
     * @param entry  伤害通道条目（已注册通道）
     * @param amount 受伤修正前的通道数值
     * @return 修正后的数值, 下限 0
     */
    public static double apply(LivingEntity target, DamageChannelEntry entry, double amount) {
        requireServerTarget(target);
        Objects.requireNonNull(entry, "entry");
        if (!Double.isFinite(amount)) {
            throw new IllegalArgumentException("Amount must be finite, got " + amount);
        }
        DamageChannelDefinition definition = DamageChannelRegistry.get(entry.channelId())
                .orElseThrow(() -> {
                    return new IllegalArgumentException("Unregistered damage channel: " + entry.channelId());
                });
        List<ModifierEntry> modifiers = ModifierRuntime.damageTakenStore().getModifiers(target.getUUID());
        List<ModifierEntry> matched = ModifierChain.collectForChannel(modifiers, definition.kind(),
                entry.channelId(), entry.effectiveElementId());
        double result = ModifierChain.apply(amount, matched);
        return Math.max(0.0D, result);
    }

    private static void requireServerTarget(LivingEntity target) {
        Objects.requireNonNull(target, "target");
        if (target.level().isClientSide()) {
            throw new IllegalStateException("Damage taken modifiers are stored server-side only");
        }
    }
}