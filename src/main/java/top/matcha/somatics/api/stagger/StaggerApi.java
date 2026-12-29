package top.matcha.somatics.api.stagger;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.common.stagger.StaggerClientCache;
import top.matcha.somatics.common.stagger.StaggerRuntime;

public class StaggerApi {

	private StaggerApi() {
	}

	// 返回目标当前全部活跃硬直的不可变有序列表（最高优先级在前）.
	public static List<StaggerState> getActive(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level().isClientSide()) {
			return StaggerClientCache.snapshot(entity.getId());
		}
		return StaggerRuntime.active(entity);
	}

	// 返回目标当前主导硬直（最高优先级条目）.
	public static Optional<StaggerState> getDominant(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level().isClientSide()) {
			return StaggerClientCache.dominant(entity.getId());
		}
		return StaggerRuntime.dominant(entity);
	}

	// 目标当前是否处于任意硬直中.
	public static boolean isStaggered(LivingEntity entity) {
		return !getActive(entity).isEmpty();
	}

	// 清除目标全部硬直（仅服务端；不发布 DamageStaggerEvent, 立即同步…
	public static int clear(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		requireServer(entity);
		return StaggerRuntime.clearTarget(entity);
	}

	// 清除目标上来自指定来源的全部硬直（仅服务端）.
	public static int clearBySource(LivingEntity entity, ResourceLocation sourceId) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(sourceId, "sourceId");
		requireServer(entity);
		return StaggerRuntime.clearBySource(entity, sourceId);
	}

	private static void requireServer(LivingEntity entity) {
		if (entity.level().isClientSide()) {
			throw new IllegalStateException("Stagger records are server-authoritative; mutations are not allowed on the client");
		}
	}
}