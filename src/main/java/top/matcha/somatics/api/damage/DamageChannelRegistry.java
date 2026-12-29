package top.matcha.somatics.api.damage;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.resources.ResourceLocation;

public class DamageChannelRegistry {

	public static final ResourceLocation SLASH = ResourceLocation.fromNamespaceAndPath("motion_value", "slash");

	public static final ResourceLocation BLUNT = ResourceLocation.fromNamespaceAndPath("motion_value", "blunt");

	public static final ResourceLocation PROJECTILE = ResourceLocation.fromNamespaceAndPath("motion_value", "projectile");

	public static final ResourceLocation GENERIC_PHYSICAL = ResourceLocation.fromNamespaceAndPath("somatics_core", "generic_physical");

	public static final ResourceLocation FIRE = ResourceLocation.fromNamespaceAndPath("somatics_core", "fire");

	public static final ResourceLocation WATER = ResourceLocation.fromNamespaceAndPath("somatics_core", "water");

	public static final ResourceLocation THUNDER = ResourceLocation.fromNamespaceAndPath("somatics_core", "thunder");

	public static final ResourceLocation ICE = ResourceLocation.fromNamespaceAndPath("somatics_core", "ice");

	public static final ResourceLocation DRAGON = ResourceLocation.fromNamespaceAndPath("somatics_core", "dragon");

	private static final Object LOCK = new Object();
	private static final AtomicReference<Map<ResourceLocation, DamageChannelDefinition>> REGISTRY =
			new AtomicReference<>(builtIns());

	private DamageChannelRegistry() {
	}

	private static Map<ResourceLocation, DamageChannelDefinition> builtIns() {
		Map<ResourceLocation, DamageChannelDefinition> map = new LinkedHashMap<>();
		map.put(SLASH, new DamageChannelDefinition(SLASH, DamageChannelKind.PHYSICAL, null));
		map.put(BLUNT, new DamageChannelDefinition(BLUNT, DamageChannelKind.PHYSICAL, null));
		map.put(PROJECTILE, new DamageChannelDefinition(PROJECTILE, DamageChannelKind.PHYSICAL, null));
		map.put(GENERIC_PHYSICAL, new DamageChannelDefinition(GENERIC_PHYSICAL, DamageChannelKind.PHYSICAL, null));
		map.put(FIRE, new DamageChannelDefinition(FIRE, DamageChannelKind.ELEMENTAL, FIRE));
		map.put(WATER, new DamageChannelDefinition(WATER, DamageChannelKind.ELEMENTAL, WATER));
		map.put(THUNDER, new DamageChannelDefinition(THUNDER, DamageChannelKind.ELEMENTAL, THUNDER));
		map.put(ICE, new DamageChannelDefinition(ICE, DamageChannelKind.ELEMENTAL, ICE));
		map.put(DRAGON, new DamageChannelDefinition(DRAGON, DamageChannelKind.ELEMENTAL, DRAGON));
		return Collections.unmodifiableMap(map);
	}

	// 注册一个伤害通道定义；定义自带的 id 必须与参数 id 一致.
	public static void register(ResourceLocation id, DamageChannelDefinition definition) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(definition, "definition");
		if (!id.equals(definition.id())) {
			throw new IllegalArgumentException("Damage channel definition id mismatch: key " + id
					+ ", definition " + definition.id());
		}
		synchronized (LOCK) {
			Map<ResourceLocation, DamageChannelDefinition> current = REGISTRY.get();
			if (current.containsKey(id)) {
				throw new IllegalStateException("Duplicate damage channel id '" + id + "'");
			}
			Map<ResourceLocation, DamageChannelDefinition> next = new LinkedHashMap<>(current);
			next.put(id, definition);
			REGISTRY.set(Collections.unmodifiableMap(next));
		}
	}

	// 按 id 查询伤害通道定义.
	public static Optional<DamageChannelDefinition> get(ResourceLocation id) {
		Objects.requireNonNull(id, "id");
		return Optional.ofNullable(REGISTRY.get().get(id));
	}

	// 判断某 id 是否已注册.
	public static boolean isRegistered(ResourceLocation id) {
		Objects.requireNonNull(id, "id");
		return REGISTRY.get().containsKey(id);
	}

	// 返回全部已注册通道定义的不可变有序快照（内置在前, 自定义按注册顺序）.
	public static Map<ResourceLocation, DamageChannelDefinition> getAll() {
		return REGISTRY.get();
	}
}