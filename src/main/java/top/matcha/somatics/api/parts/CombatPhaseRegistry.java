package top.matcha.somatics.api.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

public class CombatPhaseRegistry {
	private static final Object LOCK = new Object();
	private static final Map<EntityType<?>, Map<ResourceLocation, CombatPhaseDefinition>> DEFINITIONS = new LinkedHashMap<>();

	// 禁止实例化战斗阶段注册表.
	private CombatPhaseRegistry() {
	}

	// 为实体类型登记阶段定义，同类型重复 id 拒绝.
	public static void register(EntityType<?> type, CombatPhaseDefinition... definitions) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(definitions, "definitions");
		synchronized (LOCK) {
			Map<ResourceLocation, CombatPhaseDefinition> merged = new LinkedHashMap<>(DEFINITIONS.getOrDefault(type, Map.of()));
			for (CombatPhaseDefinition definition : definitions) {
				Objects.requireNonNull(definition, "definition");
				if (merged.containsKey(definition.id())) {
					throw new IllegalStateException("Duplicate combat phase id '" + definition.id() + "' for " + type);
				}
				merged.put(definition.id(), definition);
			}
			DEFINITIONS.put(type, Collections.unmodifiableMap(merged));
		}
	}

	// 按优先级降序返回指定实体类型的阶段列表.
	public static List<CombatPhaseDefinition> getDefinitions(EntityType<?> type) {
		Objects.requireNonNull(type, "type");
		synchronized (LOCK) {
			List<CombatPhaseDefinition> list = new ArrayList<>(DEFINITIONS.getOrDefault(type, Map.of()).values());
			list.sort(Comparator.comparingInt(CombatPhaseDefinition::priority).reversed());
			return List.copyOf(list);
		}
	}

	// 查询指定实体类型与 id 的阶段定义.
	public static Optional<CombatPhaseDefinition> get(EntityType<?> type, ResourceLocation id) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(id, "id");
		synchronized (LOCK) {
			return Optional.ofNullable(DEFINITIONS.getOrDefault(type, Map.of()).get(id));
		}
	}

	// 清空定义，仅用于纯 Java 自检隔离.
	public static void clearForTests() {
		synchronized (LOCK) {
			DEFINITIONS.clear();
		}
	}
}