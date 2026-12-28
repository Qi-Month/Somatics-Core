package top.matcha.somatics.api.state;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.resources.ResourceLocation;

/**
 * 实体状态的静态注册表：按唯一 id 登记 {@link EntityStateDefinition}.
 *
 * <p>规则：</p>
 * <ul>
 *     <li>代码注册, 由使用方登记状态 id 与定义；本库不预注册任何具体状态；</li>
 *     <li>同一 id 重复注册抛出 {@link IllegalStateException}, 原注册保持不变；</li>
 *     <li>注册表线程安全, 读取无锁；注册应在模组初始化阶段完成；</li>
 *     <li>所有读取结果都是不可变快照.</li>
 * </ul>
 */
public final class EntityStateRegistry {

    private static final Object LOCK = new Object();
    private static final AtomicReference<Map<ResourceLocation, EntityStateDefinition>> REGISTRY =
            new AtomicReference<>(Map.of());

    private EntityStateRegistry() {
    }

    /**
     * 登记一个实体状态定义.
     *
     * @param id         状态唯一 id
     * @param definition 状态定义
     * @throws NullPointerException  id 或 definition 为 null
     * @throws IllegalStateException 该 id 已被注册
     */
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

    /**
     * 按 id 查询状态定义.
     *
     * @param id 状态 id
     * @return 定义；未注册时为空
     */
    public static Optional<EntityStateDefinition> get(ResourceLocation id) {
        Objects.requireNonNull(id, "id");
        return Optional.ofNullable(REGISTRY.get().get(id));
    }

    /**
     * 判断某 id 是否已注册.
     *
     * @param id 状态 id
     * @return 已注册返回 true
     */
    public static boolean isRegistered(ResourceLocation id) {
        Objects.requireNonNull(id, "id");
        return REGISTRY.get().containsKey(id);
    }

    /**
     * 返回当前全部已注册状态定义的不可变有序快照（按注册顺序）.
     *
     * @return 状态 id 到定义的不可变 Map
     */
    public static Map<ResourceLocation, EntityStateDefinition> getAll() {
        return REGISTRY.get();
    }
}