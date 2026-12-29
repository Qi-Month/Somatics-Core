package top.matcha.somatics.api.parts;

import java.util.Objects;
import java.util.OptionalInt;
import net.minecraft.world.entity.Entity;
import top.matcha.somatics.common.parts.TemporaryEntityRuntime;

public class TemporaryEntityApi {
	public static final int DEFAULT_LIFETIME_TICKS = 6000;

	// 禁止实例化临时实体 API.
	public TemporaryEntityApi() {
	}

	// 为实体安排服务端有限时长后自动移除.
	public static void scheduleDespawn(Entity entity, int lifetimeTicks) {
		Objects.requireNonNull(entity, "entity");
		TemporaryEntityRuntime.schedule(entity, lifetimeTicks);
	}

	// 取消实体已安排的自动移除计划.
	public static void cancelDespawn(Entity entity) {
		Objects.requireNonNull(entity, "entity");
		TemporaryEntityRuntime.cancel(entity);
	}

	// 判断实体是否存在自动移除计划.
	public static boolean hasDespawnSchedule(Entity entity) {
		Objects.requireNonNull(entity, "entity");
		return TemporaryEntityRuntime.hasSchedule(entity);
	}

	// 返回实体剩余存活 tick，未安排时为空.
	public static OptionalInt getRemainingTicks(Entity entity) {
		Objects.requireNonNull(entity, "entity");
		return TemporaryEntityRuntime.getRemaining(entity);
	}
}