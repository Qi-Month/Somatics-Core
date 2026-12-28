package top.matcha.somatics.api.stagger;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.common.stagger.StaggerClientCache;
import top.matcha.somatics.common.stagger.StaggerRuntime;

/**
 * 硬直只读查询与清除 API：服务端读取权威账本, 客户端读取同步快照与本地倒计时.
 */
public final class StaggerApi {

    private StaggerApi() {
    }

    /**
     * 返回目标当前全部活跃硬直的不可变有序列表（最高优先级在前）.
     *
     * @param entity 目标实体
     * @return 活跃硬直列表；无硬直为空列表
     */
    public static List<StaggerState> getActive(LivingEntity entity) {
        Objects.requireNonNull(entity, "entity");
        if (entity.level().isClientSide()) {
            return StaggerClientCache.snapshot(entity.getId());
        }
        return StaggerRuntime.active(entity);
    }

    /**
     * 返回目标当前主导硬直（最高优先级条目）.
     *
     * @param entity 目标实体
     * @return 主导硬直；无硬直为 empty
     */
    public static Optional<StaggerState> getDominant(LivingEntity entity) {
        Objects.requireNonNull(entity, "entity");
        if (entity.level().isClientSide()) {
            return StaggerClientCache.dominant(entity.getId());
        }
        return StaggerRuntime.dominant(entity);
    }

    /**
     * 目标当前是否处于任意硬直中.
     *
     * @param entity 目标实体
     * @return 存在活跃硬直条目返回 true
     */
    public static boolean isStaggered(LivingEntity entity) {
        return !getActive(entity).isEmpty();
    }

    /**
     * 清除目标全部硬直（仅服务端；不发布 DamageStaggerEvent, 立即同步空快照）.
     *
     * @param entity 目标实体（服务端）
     * @return 实际移除的硬直条目数量
     * @throws IllegalStateException 在客户端调用
     */
    public static int clear(LivingEntity entity) {
        Objects.requireNonNull(entity, "entity");
        requireServer(entity);
        return StaggerRuntime.clearTarget(entity);
    }

    /**
     * 清除目标上来自指定来源的全部硬直（仅服务端）.
     *
     * @param entity   目标实体（服务端）
     * @param sourceId 来源标识
     * @return 实际移除的硬直条目数量
     * @throws IllegalStateException 在客户端调用
     */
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