package top.matcha.somatics.api.stagger;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.modifier.ModifierKeys;

/**
 * 冲击类型注册表：内置物理/咆哮/风压/震击, 使用方可注册新的特殊硬直类型.
 */
public final class ImpactTypeRegistry {

    /** 物理冲击类型 somatics_core:physical. */
    public static final ResourceLocation PHYSICAL = id("physical");
    /** 咆哮冲击类型 somatics_core:roar. */
    public static final ResourceLocation ROAR = id("roar");
    /** 风压冲击类型 somatics_core:wind. */
    public static final ResourceLocation WIND = id("wind");
    /** 震击冲击类型 somatics_core:tremor. */
    public static final ResourceLocation TREMOR = id("tremor");

    private static final Object LOCK = new Object();
    private static final AtomicReference<Map<ResourceLocation, ImpactTypeDefinition>> REGISTRY =
            new AtomicReference<>(builtins());

    private ImpactTypeRegistry() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("somatics_core", path);
    }

    private static Map<ResourceLocation, ImpactTypeDefinition> builtins() {
        Map<ResourceLocation, ImpactTypeDefinition> map = new LinkedHashMap<>();
        map.put(PHYSICAL, new ImpactTypeDefinition(0, null));
        map.put(ROAR, new ImpactTypeDefinition(-1, ModifierKeys.ROAR_RESISTANCE));
        map.put(WIND, new ImpactTypeDefinition(-1, ModifierKeys.WIND_RESISTANCE));
        map.put(TREMOR, new ImpactTypeDefinition(-1, ModifierKeys.TREMOR_RESISTANCE));
        return Collections.unmodifiableMap(map);
    }

    /**
     * 注册一个新的冲击类型；重复 id 抛出 IllegalStateException, 原注册保持不变.
     *
     * @param id         类型 id
     * @param definition 类型定义
     */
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

    /** 按 id 查询冲击类型定义. */
    public static Optional<ImpactTypeDefinition> get(ResourceLocation id) {
        Objects.requireNonNull(id, "id");
        return Optional.ofNullable(REGISTRY.get().get(id));
    }

    /** 判断冲击类型是否已注册. */
    public static boolean isRegistered(ResourceLocation id) {
        Objects.requireNonNull(id, "id");
        return REGISTRY.get().containsKey(id);
    }

    /**
     * 按 id 查询冲击类型, 未注册抛出 IllegalArgumentException.
     *
     * @param id 类型 id
     * @return 类型定义
     */
    public static ImpactTypeDefinition require(ResourceLocation id) {
        return get(id).orElseThrow(() -> {
            return new IllegalArgumentException("Unregistered impact type id '" + id + "'");
        });
    }

    /** 返回包含内置类型在内的全部定义的不可变有序快照. */
    public static Map<ResourceLocation, ImpactTypeDefinition> getAll() {
        return REGISTRY.get();
    }
}