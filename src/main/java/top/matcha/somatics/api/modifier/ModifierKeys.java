package top.matcha.somatics.api.modifier;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.attribute.AttributeIds;
import top.matcha.somatics.api.damage.DamageChannelKind;

/**
 * 本库修正器使用的通用键常量.
 *
 * <p>{@link #DEFENSE} 是防御修正键, 与防御属性 id 相同；属性耐性修正键直接使用元素 id.
 * 受伤修正键包括 {@link #ALL_DAMAGE}、{@link #PHYSICAL_DAMAGE}、{@link #ELEMENTAL_DAMAGE}、
 * 通道 id 与条目有效 elementId. 硬直相关键由硬直结算读取.</p>
 */
public final class ModifierKeys {

    /** 防御力键, 即 somatics_core:defense. */
    public static final ResourceLocation DEFENSE = AttributeIds.DEFENSE;
    /** 全部伤害受伤修正键 somatics_core:all_damage. */
    public static final ResourceLocation ALL_DAMAGE = id("all_damage");
    /** 物理伤害受伤修正键 somatics_core:physical_damage. */
    public static final ResourceLocation PHYSICAL_DAMAGE = id("physical_damage");
    /** 属性伤害受伤修正键 somatics_core:elemental_damage. */
    public static final ResourceLocation ELEMENTAL_DAMAGE = id("elemental_damage");
    /** 霸体等级键 somatics_core:super_armor_level, 基础值 0, 结果夹到 0..5. */
    public static final ResourceLocation SUPER_ARMOR_LEVEL = id("super_armor_level");
    /** 通用硬直抗性键 somatics_core:stagger_resistance, 对所有冲击类型生效. */
    public static final ResourceLocation STAGGER_RESISTANCE = id("stagger_resistance");
    /** 咆哮抗性键 somatics_core:roar_resistance. */
    public static final ResourceLocation ROAR_RESISTANCE = id("roar_resistance");
    /** 风压抗性键 somatics_core:wind_resistance. */
    public static final ResourceLocation WIND_RESISTANCE = id("wind_resistance");
    /** 震击抗性键 somatics_core:tremor_resistance. */
    public static final ResourceLocation TREMOR_RESISTANCE = id("tremor_resistance");

    private ModifierKeys() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("somatics_core", path);
    }

    /**
     * 返回伤害通道类别对应的受伤修正种类键.
     *
     * @param kind 通道类别
     * @return 物理通道返回 physical_damage 键, 属性通道返回 elemental_damage 键
     */
    public static ResourceLocation kindKey(DamageChannelKind kind) {
        Objects.requireNonNull(kind, "kind");
        switch (kind) {
            case PHYSICAL:
                return PHYSICAL_DAMAGE;
            case ELEMENTAL:
                return ELEMENTAL_DAMAGE;
            default:
                throw new IllegalArgumentException("Unsupported damage channel kind: " + kind);
        }
    }
}