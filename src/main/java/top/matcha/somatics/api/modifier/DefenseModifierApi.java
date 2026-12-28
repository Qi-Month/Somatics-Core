package top.matcha.somatics.api.modifier;

import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraftforge.registries.RegistryObject;
import top.matcha.somatics.common.attributes.SomaticsAttributes;
import top.matcha.somatics.common.modifier.ModifierRuntime;

/**
 * 防御力与属性耐性的临时修正器 API.
 *
 * <p>有效值 = 基础属性值（防御键 {@code somatics_core:defense} 取防御属性, 耐性键取元素 id
 * 对应的内置耐性属性；自定义元素基础值为 0）叠加同键修正器链, 再夹到防御力 [0, 9999]
 * 或耐性 [-100, 100]. 修正器仅服务端权威存储；同一 (目标, 键, 来源) 再次添加覆盖旧记录并重置时长.
 * add/remove/getModifiers 也接受硬直修正键（super_armor_level、stagger_resistance、roar_resistance、
 * wind_resistance、tremor_resistance 及自定义冲击类型专属键）, 由 StaggerCalculator 解释；
 * getEffective 仅用于防御力与属性耐性, 不用于硬直键.</p>
 */
public final class DefenseModifierApi {

    private DefenseModifierApi() {
    }

    /**
     * 添加一条默认优先级（0）的防御/耐性修正器.
     *
     * @param sourceId     来源 id
     * @param target       目标实体（服务端）
     * @param statKey      防御键 somatics_core:defense, 或耐性键（元素 id）
     * @param operation    运算方式
     * @param value        运算数值, 必须有限
     * @param durationTicks 持续时长：负数永久, 0 当前 tick 末到期, 正数 tick 数
     */
    public static void add(ResourceLocation sourceId, LivingEntity target, ResourceLocation statKey,
                           ModifierOperation operation, double value, int durationTicks) {
        add(sourceId, target, statKey, operation, value, 0, durationTicks);
    }

    /**
     * 添加一条带优先级的防御/耐性修正器；同 (目标, 键, 来源) 已存在时覆盖并重置时长.
     *
     * @param sourceId      来源 id
     * @param target        目标实体（服务端）
     * @param statKey       防御键 somatics_core:defense, 或耐性键（元素 id）
     * @param operation     运算方式
     * @param value         运算数值, 必须有限
     * @param priority      执行优先级, 数值越小越先执行
     * @param durationTicks 持续时长：负数永久, 0 当前 tick 末到期, 正数 tick 数
     */
    public static void add(ResourceLocation sourceId, LivingEntity target, ResourceLocation statKey,
                           ModifierOperation operation, double value, int priority, int durationTicks) {
        requireServerTarget(target);
        ModifierEntry entry = new ModifierEntry(sourceId, statKey, operation, value, priority, durationTicks);
        ModifierRuntime.defenseStore().add(target.getUUID(), entry);
    }

    /**
     * 移除指定目标、键与来源的防御/耐性修正器.
     *
     * @param sourceId 来源 id
     * @param target   目标实体（服务端）
     * @param statKey  防御键或耐性键
     * @return 确实移除返回 true
     */
    public static boolean remove(ResourceLocation sourceId, LivingEntity target, ResourceLocation statKey) {
        requireServerTarget(target);
        Objects.requireNonNull(sourceId, "sourceId");
        Objects.requireNonNull(statKey, "statKey");
        return ModifierRuntime.defenseStore().remove(target.getUUID(), statKey, sourceId);
    }

    /**
     * 读取指定属性的基础值（原版属性实例当前值, 不含本库修正器链）.
     *
     * @param target  目标实体（服务端）
     * @param statKey 防御键或耐性键（元素 id）
     * @return 基础值；自定义元素或缺少属性实例时为 0
     */
    public static double getBaseValue(LivingEntity target, ResourceLocation statKey) {
        requireServerTarget(target);
        Objects.requireNonNull(statKey, "statKey");
        return baseValue(target, statKey);
    }

    /**
     * 计算某个防御/耐性键的有效值（基础属性值 + 修正器链 + 范围夹取）.
     *
     * @param target  目标实体（服务端）
     * @param statKey 防御键 somatics_core:defense 或耐性键（元素 id）
     * @return 有效防御力（[0, 9999]）或有效耐性（[-100, 100]）
     */
    public static double getEffective(LivingEntity target, ResourceLocation statKey) {
        requireServerTarget(target);
        Objects.requireNonNull(statKey, "statKey");
        double base = baseValue(target, statKey);
        List<ModifierEntry> modifiers = ModifierRuntime.defenseStore().getModifiers(target.getUUID(), statKey);
        if (ModifierKeys.DEFENSE.equals(statKey)) {
            return DefenseMath.effectiveDefense(base, modifiers);
        }
        return DefenseMath.effectiveResistance(base, modifiers);
    }

    /**
     * 返回目标全部防御/耐性修正器的不可变快照（注册先后）.
     *
     * @param target 目标实体（服务端）
     * @return 修正器列表
     */
    public static List<ModifierEntry> getModifiers(LivingEntity target) {
        requireServerTarget(target);
        return ModifierRuntime.defenseStore().getModifiers(target.getUUID());
    }

    /**
     * 返回目标在指定防御/耐性键下的修正器不可变快照（注册先后）.
     *
     * @param target  目标实体（服务端）
     * @param statKey 防御键或耐性键
     * @return 修正器列表
     */
    public static List<ModifierEntry> getModifiers(LivingEntity target, ResourceLocation statKey) {
        requireServerTarget(target);
        Objects.requireNonNull(statKey, "statKey");
        return ModifierRuntime.defenseStore().getModifiers(target.getUUID(), statKey);
    }

    private static double baseValue(LivingEntity target, ResourceLocation statKey) {
        if (ModifierKeys.DEFENSE.equals(statKey)) {
            return attributeValue(target, SomaticsAttributes.DEFENSE);
        }
        RegistryObject<Attribute> resistanceAttribute = SomaticsAttributes.resistanceAttribute(statKey);
        if (resistanceAttribute == null) {
            return 0.0D;
        }
        return attributeValue(target, resistanceAttribute);
    }

    private static double attributeValue(LivingEntity target, RegistryObject<Attribute> attribute) {
        AttributeInstance instance = target.getAttribute(attribute.get());
        if (instance == null) {
            return 0.0D;
        }
        return instance.getValue();
    }

    private static void requireServerTarget(LivingEntity target) {
        Objects.requireNonNull(target, "target");
        if (target.level().isClientSide()) {
            throw new IllegalStateException("Defense modifiers are stored server-side only");
        }
    }
}