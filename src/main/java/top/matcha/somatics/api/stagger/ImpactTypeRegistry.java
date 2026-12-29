package top.matcha.somatics.api.stagger;

import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.modifier.ModifierKeys;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

public class ImpactTypeRegistry {
	public static final ResourceLocation PHYSICAL = SomaticsCore.loadResource("physical");
	public static final ResourceLocation ROAR = SomaticsCore.loadResource("roar");
	public static final ResourceLocation WIND = SomaticsCore.loadResource("wind");
	public static final ResourceLocation TREMOR = SomaticsCore.loadResource("tremor");

	private static final Object LOCK = new Object();
	private static final AtomicReference<Map<ResourceLocation, ImpactTypeDefinition>> REGISTRY =
			new AtomicReference<>(builtins());

	private static Map<ResourceLocation, ImpactTypeDefinition> builtins() {
		Map<ResourceLocation, ImpactTypeDefinition> map = new LinkedHashMap<>();
		map.put(PHYSICAL, new ImpactTypeDefinition(0, null));
		map.put(ROAR, new ImpactTypeDefinition(-1, ModifierKeys.ROAR_RESISTANCE));
		map.put(WIND, new ImpactTypeDefinition(-1, ModifierKeys.WIND_RESISTANCE));
		map.put(TREMOR, new ImpactTypeDefinition(-1, ModifierKeys.TREMOR_RESISTANCE));
		return Collections.unmodifiableMap(map);
	}

	// 注册一个新的冲击类型；重复 id 抛出 IllegalStateException,…
	public static void register(ResourceLocation id, ImpactTypeDefinition definition) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(definition, "definition");
		synchronized (LOCK) {
			Map<ResourceLocation, ImpactTypeDefinition> current = REGISTRY.get();
			if (current.containsKey(id)) {
				throw new IllegalStateException("Duplicate impact type id '" + id + "'");
			}
			Map<ResourceLocation, ImpactTypeDefinition> next = new LinkedHashMap<>(current);
			next.put(id, definition);
			REGISTRY.set(Collections.unmodifiableMap(next));
		}
	}

	// 按 id 查询冲击类型定义.
	public static Optional<ImpactTypeDefinition> get(ResourceLocation id) {
		Objects.requireNonNull(id, "id");
		return Optional.ofNullable(REGISTRY.get().get(id));
	}

	// 判断冲击类型是否已注册.
	public static boolean isRegistered(ResourceLocation id) {
		Objects.requireNonNull(id, "id");
		return REGISTRY.get().containsKey(id);
	}

	// 按 id 查询冲击类型, 未注册抛出 IllegalArgumentExceptio…
	public static ImpactTypeDefinition require(ResourceLocation id) {
		return get(id).orElseThrow(() -> {
			return new IllegalArgumentException("Unregistered impact type id '" + id + "'");
		});
	}

	// 返回包含内置类型在内的全部定义的不可变有序快照.
	public static Map<ResourceLocation, ImpactTypeDefinition> getAll() {
		return REGISTRY.get();
	}
}