package top.matcha.somatics.api.parts;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

public class BodyPartRegistry {
	private static final Object LOCK = new Object();
	private static final AtomicReference<Map<EntityType<?>, Map<ResourceLocation, BodyPartDefinition>>> REGISTRY =
			new AtomicReference<>(Map.of());
	private static final AtomicReference<Map<ResourceLocation, BodyPartTemplate>> TEMPLATES =
			new AtomicReference<>(Map.of());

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

	// 登记一个可复用的命名部位模板.
	public static void registerTemplate(ResourceLocation templateId, BodyPartDefinition... parts) {
		Objects.requireNonNull(templateId, "templateId");
		registerTemplate(new BodyPartTemplate(templateId, parts));
	}

	// 登记一个已构造的命名部位模板.
	public static void registerTemplate(BodyPartTemplate template) {
		Objects.requireNonNull(template, "template");
		synchronized (LOCK) {
			Map<ResourceLocation, BodyPartTemplate> current = TEMPLATES.get();
			if (current.containsKey(template.id())) {
				throw new IllegalStateException("Duplicate body part template id '" + template.id() + "'");
			}
			Map<ResourceLocation, BodyPartTemplate> next = new LinkedHashMap<>(current);
			next.put(template.id(), template);
			TEMPLATES.set(Collections.unmodifiableMap(next));
		}
	}

	// 查询指定命名的部位模板.
	public static Optional<BodyPartTemplate> getTemplate(ResourceLocation templateId) {
		Objects.requireNonNull(templateId, "templateId");
		return Optional.ofNullable(TEMPLATES.get().get(templateId));
	}

	// 判断指定命名的部位模板是否已登记.
	public static boolean hasTemplate(ResourceLocation templateId) {
		Objects.requireNonNull(templateId, "templateId");
		return TEMPLATES.get().containsKey(templateId);
	}

	// 返回全部命名部位模板的不可变有序快照.
	public static Map<ResourceLocation, BodyPartTemplate> getAllTemplates() {
		return TEMPLATES.get();
	}

	// 给一个尚未登记的 EntityType 绑定模板并用子定义整条覆盖.
	public static void registerFromTemplate(EntityType<? extends LivingEntity> type, ResourceLocation templateId,
			BodyPartDefinition... overrides) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(templateId, "templateId");
		Objects.requireNonNull(overrides, "overrides");
		Map<ResourceLocation, BodyPartDefinition> overrideMap = new LinkedHashMap<>();
		for (int index = 0; index < overrides.length; index++) {
			BodyPartDefinition override = overrides[index];
			if (override == null) {
				throw new IllegalArgumentException("overrides[" + index + "] is null");
			}
			if (overrideMap.containsKey(override.id())) {
				throw new IllegalStateException("Duplicate body part override id '" + override.id() + "' for " + type);
			}
			overrideMap.put(override.id(), override);
		}
		synchronized (LOCK) {
			BodyPartTemplate template = TEMPLATES.get().get(templateId);
			if (template == null) {
				throw new IllegalArgumentException("Unknown body part template id '" + templateId + "'");
			}
			Map<EntityType<?>, Map<ResourceLocation, BodyPartDefinition>> current = REGISTRY.get();
			if (current.containsKey(type) && !current.get(type).isEmpty()) {
				throw new IllegalStateException("Body parts already registered for " + type);
			}
			Map<ResourceLocation, BodyPartDefinition> merged = new LinkedHashMap<>(template.parts());
			for (Map.Entry<ResourceLocation, BodyPartDefinition> entry : overrideMap.entrySet()) {
				merged.put(entry.getKey(), entry.getValue());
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