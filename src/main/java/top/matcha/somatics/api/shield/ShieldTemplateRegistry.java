package top.matcha.somatics.api.shield;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

public class ShieldTemplateRegistry {
	private static final Object LOCK = new Object();
	private static final Map<ResourceLocation, ShieldTemplate> TEMPLATES = new LinkedHashMap<>();

	// 禁止实例化护盾模板注册表.
	private ShieldTemplateRegistry() {
	}

	// 登记可序列化护盾模板，重复 id 拒绝.
	public static void register(ShieldTemplate template) {
		Objects.requireNonNull(template, "template");
		synchronized (LOCK) {
			if (TEMPLATES.containsKey(template.id())) {
				throw new IllegalStateException("Duplicate shield template id '" + template.id() + "'");
			}
			TEMPLATES.put(template.id(), template);
		}
	}

	// 按 id 查询护盾模板.
	public static Optional<ShieldTemplate> get(ResourceLocation id) {
		Objects.requireNonNull(id, "id");
		synchronized (LOCK) {
			return Optional.ofNullable(TEMPLATES.get(id));
		}
	}

	// 返回全部模板的不可变有序快照.
	public static Map<ResourceLocation, ShieldTemplate> getAll() {
		synchronized (LOCK) {
			return Collections.unmodifiableMap(new LinkedHashMap<>(TEMPLATES));
		}
	}

	// 清空模板，仅用于纯 Java 自检隔离.
	public static void clearForTests() {
		synchronized (LOCK) {
			TEMPLATES.clear();
		}
	}
}