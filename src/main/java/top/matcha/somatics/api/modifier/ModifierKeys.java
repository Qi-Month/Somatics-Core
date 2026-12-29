package top.matcha.somatics.api.modifier;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.attribute.AttributeIds;
import top.matcha.somatics.api.damage.DamageChannelKind;

public class ModifierKeys {

	public static final ResourceLocation DEFENSE = AttributeIds.DEFENSE;

	public static final ResourceLocation ALL_DAMAGE = id("all_damage");

	public static final ResourceLocation PHYSICAL_DAMAGE = id("physical_damage");

	public static final ResourceLocation ELEMENTAL_DAMAGE = id("elemental_damage");

	public static final ResourceLocation SUPER_ARMOR_LEVEL = id("super_armor_level");

	public static final ResourceLocation STAGGER_RESISTANCE = id("stagger_resistance");

	public static final ResourceLocation ROAR_RESISTANCE = id("roar_resistance");

	public static final ResourceLocation WIND_RESISTANCE = id("wind_resistance");

	public static final ResourceLocation TREMOR_RESISTANCE = id("tremor_resistance");

	private ModifierKeys() {
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("somatics_core", path);
	}

	// 返回某个计数器有效阈值的修正键.
	public static ResourceLocation counterThresholdKey(ResourceLocation counterId) {
		Objects.requireNonNull(counterId, "counterId");
		return ResourceLocation.fromNamespaceAndPath("somatics_core", "counter_threshold/" + counterId.getNamespace() + "/" + counterId.getPath());
	}

	// 返回某个计数器单层抗性增量的修正键.
	public static ResourceLocation counterResistanceKey(ResourceLocation counterId) {
		Objects.requireNonNull(counterId, "counterId");
		return ResourceLocation.fromNamespaceAndPath("somatics_core", "counter_resistance/" + counterId.getNamespace() + "/" + counterId.getPath());
	}

	// 返回某个玩家状态值有效上限的修正键.
	public static ResourceLocation playerStateMaxKey(ResourceLocation valueId) {
		Objects.requireNonNull(valueId, "valueId");
		return ResourceLocation.fromNamespaceAndPath("somatics_core", "player_state_max/" + valueId.getNamespace() + "/" + valueId.getPath());
	}

	// 返回伤害通道类别对应的受伤修正种类键.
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