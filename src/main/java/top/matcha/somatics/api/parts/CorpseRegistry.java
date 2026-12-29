package top.matcha.somatics.api.parts;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.world.entity.EntityType;

public class CorpseRegistry {
	private static final Object LOCK = new Object();
	private static final Map<EntityType<?>, CorpseSpawner> SPAWNERS = new LinkedHashMap<>();
	private static final Map<EntityType<?>, Integer> LIFETIMES = new LinkedHashMap<>();
	public static final int DEFAULT_LIFETIME_TICKS = TemporaryEntityApi.DEFAULT_LIFETIME_TICKS;

	// 禁止实例化遗体注册表.
	private CorpseRegistry() {
	}

	// 为原实体类型登记遗体生成回调，重复类型拒绝.
	public static void register(EntityType<?> sourceType, CorpseSpawner spawner) {
		register(sourceType, spawner, DEFAULT_LIFETIME_TICKS);
	}

	// 为原实体类型登记遗体生成回调与自动移除时长.
	public static void register(EntityType<?> sourceType, CorpseSpawner spawner, int lifetimeTicks) {
		Objects.requireNonNull(sourceType, "sourceType");
		Objects.requireNonNull(spawner, "spawner");
		if (lifetimeTicks <= 0) {
			throw new IllegalArgumentException("lifetimeTicks must be > 0, got " + lifetimeTicks);
		}
		synchronized (LOCK) {
			if (SPAWNERS.containsKey(sourceType)) {
				throw new IllegalStateException("Duplicate corpse spawner for " + sourceType);
			}
			SPAWNERS.put(sourceType, spawner);
			LIFETIMES.put(sourceType, lifetimeTicks);
		}
	}

	// 查询指定原实体类型的遗体生成回调.
	public static Optional<CorpseSpawner> get(EntityType<?> sourceType) {
		Objects.requireNonNull(sourceType, "sourceType");
		synchronized (LOCK) {
			return Optional.ofNullable(SPAWNERS.get(sourceType));
		}
	}

	// 查询原实体类型对应遗体的自动移除时长.
	public static OptionalInt getLifetimeTicks(EntityType<?> sourceType) {
		Objects.requireNonNull(sourceType, "sourceType");
		synchronized (LOCK) {
			Integer lifetime = LIFETIMES.get(sourceType);
			if (lifetime == null) {
				return OptionalInt.empty();
			}
			return OptionalInt.of(lifetime);
		}
	}

	// 清空遗体注册，仅用于纯 Java 自检隔离.
	public static void clearForTests() {
		synchronized (LOCK) {
			SPAWNERS.clear();
			LIFETIMES.clear();
		}
	}
}