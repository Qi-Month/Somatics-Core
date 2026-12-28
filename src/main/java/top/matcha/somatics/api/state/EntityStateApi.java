package top.matcha.somatics.api.state;

import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.common.state.EntityStateClientCache;
import top.matcha.somatics.common.state.EntityStateRuntime;

/**
 * 实体状态的对外 API（增删改仅服务端权威; 查询在两端共用）.
 *
 * <p>服务端查询读取权威账本；客户端查询读取本库通过 SimpleChannel 同步到客户端的快照,
 * 剩余时长由客户端本地倒计时推进, 下一次服务端快照覆盖本地值. 客户端不发布状态事件,
 * 调用 add/remove/clear 抛出 {@link IllegalStateException}.</p>
 *
 * <p>时长语义：-1 永久；0 与 1 都在当前服务端 tick 末到期；N >= 1 共生效 N 个服务端 tick.
 * 状态 id 必须先用 {@link EntityStateRegistry#register} 注册.</p>
 */
public final class EntityStateApi {

    private EntityStateApi() {
    }

    /**
     * 为目标添加状态, 未显式给出时长时使用注册定义的默认时长.
     *
     * <p>对已存在状态再次添加只刷新时长, 不重发 {@link EntityStateEnteredEvent}.</p>
     *
     * @param entity  目标实体（服务端）
     * @param stateId 已注册的状态 id
     * @return 成功加入或刷新返回 true；进入事件被取消时返回 false
     * @throws NullPointerException      entity 或 stateId 为 null
     * @throws IllegalArgumentException  stateId 未注册, 或 duration 非法
     * @throws IllegalStateException     在客户端调用
     */
    public static boolean add(LivingEntity entity, ResourceLocation stateId) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(stateId, "stateId");
        requireServer(entity);
        EntityStateDefinition definition = requireRegistered(stateId);
        return EntityStateRuntime.add(entity, stateId, definition.defaultDurationTicks());
    }

    /**
     * 为目标添加状态并显式指定本次时长, 覆盖注册定义的默认时长.
     *
     * <p>时长必须为 -1（永久）或非负整数. 对已存在状态再次添加只刷新时长, 不重发进入事件.</p>
     *
     * @param entity        目标实体（服务端）
     * @param stateId       已注册的状态 id
     * @param durationTicks 本次时长（-1 永久或非负 tick 数）
     * @return 成功加入或刷新返回 true；进入事件被取消时返回 false
     * @throws NullPointerException      entity 或 stateId 为 null
     * @throws IllegalArgumentException  stateId 未注册, 或 durationTicks 小于 -1
     * @throws IllegalStateException     在客户端调用
     */
    public static boolean add(LivingEntity entity, ResourceLocation stateId, int durationTicks) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(stateId, "stateId");
        requireServer(entity);
        requireRegistered(stateId);
        EntityStateDefinition.validateDuration(durationTicks);
        return EntityStateRuntime.add(entity, stateId, durationTicks);
    }

    /**
     * 从目标移除指定状态（服务端）.
     * 确实移除时随后发布 {@link EntityStateExitedEvent}, 原因为 {@link StateExitReason#REMOVED_BY_API}.
     *
     * @param entity  目标实体（服务端）
     * @param stateId 状态 id
     * @return 确实移除返回 true；目标没有该状态返回 false 且不发布事件
     * @throws IllegalStateException 在客户端调用
     */
    public static boolean remove(LivingEntity entity, ResourceLocation stateId) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(stateId, "stateId");
        requireServer(entity);
        return EntityStateRuntime.remove(entity, stateId);
    }

    /**
     * 移除目标当前全部状态（服务端）, 按首次加入顺序逐个发布退出事件（原因 REMOVED_BY_API）.
     * 监听者在本调用期间新加入的状态不属于本次清除范围, 会保留.
     *
     * @param entity 目标实体（服务端）
     * @return 实际移除的状态数量
     * @throws IllegalStateException 在客户端调用
     */
    public static int clear(LivingEntity entity) {
        Objects.requireNonNull(entity, "entity");
        requireServer(entity);
        return EntityStateRuntime.clear(entity);
    }

    /**
     * 查询目标当前是否处于指定状态.
     *
     * @param entity  目标实体
     * @param stateId 状态 id
     * @return 处于该状态返回 true
     */
    public static boolean has(LivingEntity entity, ResourceLocation stateId) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(stateId, "stateId");
        if (entity.level().isClientSide()) {
            return EntityStateClientCache.has(entity.getId(), stateId);
        }
        return EntityStateRuntime.has(entity, stateId);
    }

    /**
     * 查询目标指定状态的剩余时长.
     *
     * @param entity  目标实体
     * @param stateId 状态 id
     * @return 不存在为 empty；永久为 -1；否则为当前剩余 tick 数（客户端为本地倒计时估值）
     */
    public static OptionalInt getRemainingTicks(LivingEntity entity, ResourceLocation stateId) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(stateId, "stateId");
        if (entity.level().isClientSide()) {
            return EntityStateClientCache.getRemaining(entity.getId(), stateId);
        }
        return EntityStateRuntime.getRemainingTicks(entity, stateId);
    }

    /**
     * 查询目标全部活跃状态的不可变快照, 按首次加入顺序排列.
     *
     * @param entity 目标实体
     * @return 状态 id 到剩余时长的不可变有序 Map；无活跃状态为空 Map
     */
    public static Map<ResourceLocation, Integer> getActiveStates(LivingEntity entity) {
        Objects.requireNonNull(entity, "entity");
        if (entity.level().isClientSide()) {
            return EntityStateClientCache.snapshot(entity.getId());
        }
        return EntityStateRuntime.getActiveStates(entity);
    }

    private static void requireServer(LivingEntity entity) {
        if (entity.level().isClientSide()) {
            throw new IllegalStateException("Entity states are server-authoritative; mutations are not allowed on the client");
        }
    }

    private static EntityStateDefinition requireRegistered(ResourceLocation stateId) {
        return EntityStateRegistry.get(stateId).orElseThrow(
                () -> new IllegalArgumentException("Unregistered entity state id '" + stateId + "'"));
    }
}