package top.matcha.somatics.api.shield;

import net.minecraft.resources.ResourceLocation;

public interface ShieldSpec {
	// 返回护盾来源标识.
	ResourceLocation sourceId();

	// 返回护盾类型.
	ShieldType getShieldType();

	// 添加时声明的持续时长（tick）.
	int durationTicks();
}