package top.matcha.somatics.api.state;

import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.common.state.EntityStateClientCache;
import top.matcha.somatics.common.state.EntityStateRuntime;

public class EntityStateApi {

	private EntityStateApi() {
	}

	// 为目标添加状态, 未显式给出时长时使用注册定义的默认时长.
	public static boolean add(LivingEntity entity, ResourceLocation stateId) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(stateId, "stateId");
		requireServer(entity);
		EntityStateDefinition definition = requireRegistered(stateId);
		return EntityStateRuntime.add(entity, stateId, definition.defaultDurationTicks());
	}

	// 为目标添加状态并显式指定本次时长, 覆盖注册定义的默认时长.
	public static boolean add(LivingEntity entity, ResourceLocation stateId, int durationTicks) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(stateId, "stateId");
		requireServer(entity);
		requireRegistered(stateId);
		EntityStateDefinition.validateDuration(durationTicks);
		return EntityStateRuntime.add(entity, stateId, durationTicks);
	}

	// 从目标移除指定状态（服务端）.
	public static boolean remove(LivingEntity entity, ResourceLocation stateId) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(stateId, "stateId");
		requireServer(entity);
		return EntityStateRuntime.remove(entity, stateId);
	}

	// 移除目标当前全部状态（服务端）, 按首次加入顺序逐个发布退出事件（原因 REMOVE…
	public static int clear(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		requireServer(entity);
		return EntityStateRuntime.clear(entity);
	}

	// 查询目标当前是否处于指定状态.
	public static boolean has(LivingEntity entity, ResourceLocation stateId) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(stateId, "stateId");
		if (entity.level().isClientSide()) {
			return EntityStateClientCache.has(entity.getId(), stateId);
		}
		return EntityStateRuntime.has(entity, stateId);
	}

	// 查询目标指定状态的剩余时长.
	public static OptionalInt getRemainingTicks(LivingEntity entity, ResourceLocation stateId) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(stateId, "stateId");
		if (entity.level().isClientSide()) {
			return EntityStateClientCache.getRemaining(entity.getId(), stateId);
		}
		return EntityStateRuntime.getRemainingTicks(entity, stateId);
	}

	// 查询目标全部活跃状态的不可变快照, 按首次加入顺序排列.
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
				() -> {
					return new IllegalArgumentException("Unregistered entity state id '" + stateId + "'");
				});
	}
}