package top.matcha.somatics.api.parts;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

@FunctionalInterface
public interface CarveCountModifier {
	// 按玩家技能或状态修正一次遗体的剥取次数.
	int modify(ServerPlayer player, EntityType<?> sourceType, int baseCount, Entity corpse);
}