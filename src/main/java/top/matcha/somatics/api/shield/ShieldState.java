package top.matcha.somatics.api.shield;

import net.minecraft.resources.ResourceLocation;

public interface ShieldState {
	// 添加时使用的规格.
	ShieldSpec spec();

	// 剩余持续时长（tick）.
	int remainingTicks();

	// 护盾类型.
	default ShieldType type() {
		return spec().getShieldType();
	}

	// 护盾来源 id.
	default ResourceLocation sourceId() {
		return spec().sourceId();
	}
}