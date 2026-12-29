package top.matcha.somatics.api.state;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.resources.ResourceLocation;

public class EntityStateRegistry {

	private static final Object LOCK = new Object();
	private static final AtomicReference<Map<ResourceLocation, EntityStateDefinition>> REGISTRY =
			new AtomicReference<>(Map.of());

	private EntityStateRegistry() {
	}

	// 登记一个实体状态定义.
	public static void register(ResourceLocation id, EntityStateDefinition definition) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(definition, "definition");
		synchronized (LOCK) {
			Map<ResourceLocation, EntityStateDefinition> current = REGISTRY.get();
			if (current.containsKey(id)) {
				throw new IllegalStateException("Duplicate entity state id '" + id + "'");
			}
			Map<ResourceLocation, EntityStateDefinition> next = new LinkedHashMap<>(current);
			next.put(id, definition);
			REGISTRY.set(Collections.unmodifiableMap(next));
		}
	}

	// 按 id 查询状态定义.
	public static Optional<EntityStateDefinition> get(ResourceLocation id) {
		Objects.requireNonNull(id, "id");
		return Optional.ofNullable(REGISTRY.get().get(id));
	}

	// 判断某 id 是否已注册.
	public static boolean isRegistered(ResourceLocation id) {
		Objects.requireNonNull(id, "id");
		return REGISTRY.get().containsKey(id);
	}

	// 返回当前全部已注册状态定义的不可变有序快照（按注册顺序）.
	public static Map<ResourceLocation, EntityStateDefinition> getAll() {
		return REGISTRY.get();
	}
}