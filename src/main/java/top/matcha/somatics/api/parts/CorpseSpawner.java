package top.matcha.somatics.api.parts;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

@FunctionalInterface
public interface CorpseSpawner {
	// 使用方按原实体类型创建并放置遗体实体.
	@Nullable Entity spawn(ServerLevel level, LivingEntity host, DamageSource source, Vec3 deathPosition);
}