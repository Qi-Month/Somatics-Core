package top.matcha.somatics.api.parts;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

public class BodyPartRegistry {

	private static final Object LOCK = new Object();
	private static final AtomicReference<Map<EntityType<?>, Map<ResourceLocation, BodyPartDefinition>>> REGISTRY =
			new AtomicReference<>(Map.of());

	private BodyPartRegistry() {
	}

	// 为一个 EntityType 注册若干部位定义.
	public static void register(EntityType<? extends LivingEntity> type, BodyPartDefinition... parts) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(parts, "parts");
		for (int i = 0; i < parts.length; i++) {
			if (parts[i] == null) {
				throw new IllegalArgumentException("parts[" + i + "] is null");
			}
		}
		if (parts.length == 0) {
			return;
		}

		synchronized (LOCK) {
			Map<EntityType<?>, Map<ResourceLocation, BodyPartDefinition>> current = REGISTRY.get();
			Map<ResourceLocation, BodyPartDefinition> merged = new LinkedHashMap<>(current.getOrDefault(type, Map.of()));
			for (BodyPartDefinition part : parts) {
				if (merged.containsKey(part.id())) {
					throw new IllegalStateException("Duplicate body part id '" + part.id() + "' for " + type);
				}
				merged.put(part.id(), part);
			}

			Map<EntityType<?>, Map<ResourceLocation, BodyPartDefinition>> next = new LinkedHashMap<>(current);
			next.put(type, Collections.unmodifiableMap(merged));
			REGISTRY.set(Collections.unmodifiableMap(next));
		}
	}

	// 查询某个 EntityType 下指定 id 的部位定义.
	public static Optional<BodyPartDefinition> get(EntityType<?> type, ResourceLocation partId) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(partId, "partId");
		return Optional.ofNullable(partsOf(type).get(partId));
	}

	// 返回某个 EntityType 的全部部位定义, 按注册顺序排列.
	public static Map<ResourceLocation, BodyPartDefinition> getAll(EntityType<?> type) {
		Objects.requireNonNull(type, "type");
		return partsOf(type);
	}

	// 判断某个 EntityType 是否至少注册了一个部位.
	public static boolean hasParts(EntityType<?> type) {
		Objects.requireNonNull(type, "type");
		return !partsOf(type).isEmpty();
	}

	// 计算某个 EntityType 的全部部位声明的碰撞箱总数（运行期实体 ID 预留用…
	public static int totalBoxCount(EntityType<?> type) {
		Objects.requireNonNull(type, "type");
		int total = 0;
		for (BodyPartDefinition definition : partsOf(type).values()) {
			total = Math.addExact(total, definition.boxCount());
		}
		return total;
	}

	private static Map<ResourceLocation, BodyPartDefinition> partsOf(EntityType<?> type) {
		return REGISTRY.get().getOrDefault(type, Map.of());
	}
}