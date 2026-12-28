package top.matcha.somatics.api.attribute;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.damage.DamageChannelRegistry;

/**
 * 本库独立实体属性的注册 id、数值范围与内置元素到耐性属性的映射.
 *
 * <p>防御力属性 {@code somatics_core:defense} 默认 0, 范围 0..9999;
 * 五种元素耐性属性 {@code somatics_core:<element>_resistance} 默认 0, 范围 -100..100
 * （负值代表易伤）. 这些属性由本库自行注册, 不读取也不修改原版 {@code Attributes.ARMOR}.</p>
 */
public final class AttributeIds {

    /** 防御力属性 id, 同时是 DefenseModifierApi 的防御键. */
    public static final ResourceLocation DEFENSE = id("defense");
    /** 火耐性属性 id. */
    public static final ResourceLocation FIRE_RESISTANCE = id("fire_resistance");
    /** 水耐性属性 id. */
    public static final ResourceLocation WATER_RESISTANCE = id("water_resistance");
    /** 雷耐性属性 id. */
    public static final ResourceLocation THUNDER_RESISTANCE = id("thunder_resistance");
    /** 冰耐性属性 id. */
    public static final ResourceLocation ICE_RESISTANCE = id("ice_resistance");
    /** 龙耐性属性 id. */
    public static final ResourceLocation DRAGON_RESISTANCE = id("dragon_resistance");

    /** 全部属性的默认值. */
    public static final double DEFAULT_VALUE = 0.0D;
    /** 防御力下限. */
    public static final double DEFENSE_MIN = 0.0D;
    /** 防御力上限. */
    public static final double DEFENSE_MAX = 9999.0D;
    /** 属性耐性下限（最大易伤）. */
    public static final double RESISTANCE_MIN = -100.0D;
    /** 属性耐性上限（完全免疫）. */
    public static final double RESISTANCE_MAX = 100.0D;

    /** 内置元素 id（也是 DefenseModifierApi 的耐性键）到耐性属性 id 的不可变映射. */
    public static final Map<ResourceLocation, ResourceLocation> RESISTANCE_ATTRIBUTE_BY_ELEMENT;

    static {
        Map<ResourceLocation, ResourceLocation> mapping = new LinkedHashMap<>();
        mapping.put(DamageChannelRegistry.FIRE, FIRE_RESISTANCE);
        mapping.put(DamageChannelRegistry.WATER, WATER_RESISTANCE);
        mapping.put(DamageChannelRegistry.THUNDER, THUNDER_RESISTANCE);
        mapping.put(DamageChannelRegistry.ICE, ICE_RESISTANCE);
        mapping.put(DamageChannelRegistry.DRAGON, DRAGON_RESISTANCE);
        RESISTANCE_ATTRIBUTE_BY_ELEMENT = Collections.unmodifiableMap(mapping);
    }

    private AttributeIds() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("somatics_core", path);
    }

    /**
     * 查询内置元素对应的耐性属性 id；自定义元素没有内置属性, 返回空.
     *
     * @param elementId 元素 id（如 {@code somatics_core:fire}）
     * @return 对应的 {@code *_resistance} 属性 id；非内置元素为空
     */
    public static Optional<ResourceLocation> resistanceAttributeFor(ResourceLocation elementId) {
        Objects.requireNonNull(elementId, "elementId");
        return Optional.ofNullable(RESISTANCE_ATTRIBUTE_BY_ELEMENT.get(elementId));
    }
}