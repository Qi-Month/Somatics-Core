package top.matcha.somatics.api.attribute;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.damage.DamageChannelRegistry;

public class AttributeIds {

	public static final ResourceLocation DEFENSE = id("defense");

	public static final ResourceLocation FIRE_RESISTANCE = id("fire_resistance");

	public static final ResourceLocation WATER_RESISTANCE = id("water_resistance");

	public static final ResourceLocation THUNDER_RESISTANCE = id("thunder_resistance");

	public static final ResourceLocation ICE_RESISTANCE = id("ice_resistance");

	public static final ResourceLocation DRAGON_RESISTANCE = id("dragon_resistance");

	public static final double DEFAULT_VALUE = 0.0D;

	public static final double DEFENSE_MIN = 0.0D;

	public static final double DEFENSE_MAX = 9999.0D;

	public static final double RESISTANCE_MIN = -100.0D;

	public static final double RESISTANCE_MAX = 100.0D;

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

	// 查询内置元素对应的耐性属性 id；自定义元素没有内置属性, 返回空.
	public static Optional<ResourceLocation> resistanceAttributeFor(ResourceLocation elementId) {
		Objects.requireNonNull(elementId, "elementId");
		return Optional.ofNullable(RESISTANCE_ATTRIBUTE_BY_ELEMENT.get(elementId));
	}
}