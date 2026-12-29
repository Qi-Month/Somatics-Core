package top.matcha.somatics.api.counter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.resources.ResourceLocation;

public class PartRuleRegistry {
	private static final Object LOCK = new Object();
	private static final AtomicReference<Map<ResourceLocation, List<PartRule>>> RULES = new AtomicReference<>(Map.of());

	private PartRuleRegistry() {
	}

	// 登记一条部位白名单规则, 同计数器可多条并存.
	public static void register(PartRule rule) {
		Objects.requireNonNull(rule, "rule");
		synchronized (LOCK) {
			Map<ResourceLocation, List<PartRule>> current = RULES.get();
			Map<ResourceLocation, List<PartRule>> next = new LinkedHashMap<>(current);
			List<PartRule> existing = current.get(rule.counterId());
			List<PartRule> updated = existing == null ? new ArrayList<>() : new ArrayList<>(existing);
			updated.add(rule);
			next.put(rule.counterId(), Collections.unmodifiableList(updated));
			RULES.set(Collections.unmodifiableMap(next));
		}
	}

	// 判断计数器在某次命中是否获得准入; 无规则时默认允许.
	public static boolean allows(ResourceLocation counterId, PartRuleContext context) {
		Objects.requireNonNull(counterId, "counterId");
		Objects.requireNonNull(context, "context");
		List<PartRule> rules = RULES.get().get(counterId);
		if (rules == null || rules.isEmpty()) {
			return true;
		}
		for (PartRule rule : rules) {
			if (rule.matches(context)) {
				return true;
			}
		}
		return false;
	}

	// 判断计数器是否登记了部位白名单规则.
	public static boolean hasRules(ResourceLocation counterId) {
		Objects.requireNonNull(counterId, "counterId");
		List<PartRule> rules = RULES.get().get(counterId);
		return rules != null && !rules.isEmpty();
	}

	// 返回某计数器全部规则的不可变有序快照.
	public static List<PartRule> rulesFor(ResourceLocation counterId) {
		Objects.requireNonNull(counterId, "counterId");
		List<PartRule> rules = RULES.get().get(counterId);
		if (rules == null) {
			return List.of();
		}
		return rules;
	}
}