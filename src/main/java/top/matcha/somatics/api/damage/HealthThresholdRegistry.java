package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

public class HealthThresholdRegistry {
	private static final Object LOCK = new Object();
	private static final Map<EntityType<?>, Map<ResourceLocation, HealthThresholdRule>> RULES = new LinkedHashMap<>();

	// 禁止实例化生命阈值注册表.
	private HealthThresholdRegistry() {
	}

	// 为指定实体类型登记生命阈值规则，重复 id 拒绝.
	public static void register(EntityType<?> type, HealthThresholdRule... rules) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(rules, "rules");
		synchronized (LOCK) {
			Map<ResourceLocation, HealthThresholdRule> merged = new LinkedHashMap<>(RULES.getOrDefault(type, Map.of()));
			for (HealthThresholdRule rule : rules) {
				Objects.requireNonNull(rule, "rule");
				if (merged.containsKey(rule.id())) {
					throw new IllegalStateException("Duplicate health threshold id '" + rule.id() + "' for " + type);
				}
				merged.put(rule.id(), rule);
			}
			RULES.put(type, Collections.unmodifiableMap(merged));
		}
	}

	// 返回指定实体类型的全部生命阈值规则.
	public static List<HealthThresholdRule> getRules(EntityType<?> type) {
		Objects.requireNonNull(type, "type");
		synchronized (LOCK) {
			return List.copyOf(RULES.getOrDefault(type, Map.of()).values());
		}
	}

	// 清空规则，仅用于纯 Java 自检隔离.
	public static void clearForTests() {
		synchronized (LOCK) {
			RULES.clear();
		}
	}
}