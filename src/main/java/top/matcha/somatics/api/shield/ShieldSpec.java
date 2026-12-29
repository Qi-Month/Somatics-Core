package top.matcha.somatics.api.shield;

import net.minecraft.resources.ResourceLocation;

public interface ShieldSpec {

	// 护盾来源标识, 用于移除, 查询与后续事件.
	ResourceLocation sourceId();

	// 护盾类型.
	ShieldType type();

	// 添加时声明的持续时长（tick）.
	int durationTicks();
}