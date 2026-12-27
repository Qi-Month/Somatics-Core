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

/**
 * 怪物部位定义的静态注册表：按 {@link EntityType} 登记 {@link BodyPartDefinition}.
 *
 * <p>规则：</p>
 * <ul>
 *     <li>代码注册；部位 id 的作用域为所属 EntityType, 不同 EntityType 可各自使用相同 id；</li>
 *     <li>同一 EntityType 内重复的 id（同一次调用内重复或跨调用重复）抛出 {@link IllegalStateException},
 *         原注册保持不变；</li>
 *     <li>一次注册多个部位具有原子性：任一 id 冲突时本次调用不写入任何定义；</li>
 *     <li>只按精确的 EntityType 查找, 不向父类型/子类型继承（EntityType 继承规则见 open_issues 第 6 条, 尚未裁定）；</li>
 *     <li>注册表线程安全, 读取无锁；注册应在模组初始化阶段完成, 运行期新增注册不会被已经创建的实体感知；</li>
 *     <li>本库不预注册任何具体部位。</li>
 * </ul>
 */
public final class BodyPartRegistry {

    private static final Object LOCK = new Object();
    private static final AtomicReference<Map<EntityType<?>, Map<ResourceLocation, BodyPartDefinition>>> REGISTRY =
            new AtomicReference<>(Map.of());

    private BodyPartRegistry() {
    }

    /**
     * 为一个 EntityType 注册若干部位定义.
     *
     * <p>空数组不产生任何注册；参数、数组元素或定义本身为 null 时抛出 {@link NullPointerException}
     * 或 {@link IllegalArgumentException}。</p>
     *
     * @param type  宿主实体类型, 宿主只限 {@link LivingEntity}
     * @param parts 要登记的部位定义, 同一调用内 id 不得重复
     * @throws IllegalStateException 任一部位 id 已为该 EntityType 注册
     */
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

    /**
     * 查询某个 EntityType 下指定 id 的部位定义.
     *
     * @param type   宿主实体类型
     * @param partId 部位 id
     * @return 部位定义；该 EntityType 未注册或没有此 id（包括仅有父类型注册）时为空
     */
    public static Optional<BodyPartDefinition> get(EntityType<?> type, ResourceLocation partId) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(partId, "partId");
        return Optional.ofNullable(partsOf(type).get(partId));
    }

    /**
     * 返回某个 EntityType 的全部部位定义, 按注册顺序排列.
     *
     * <p>未注册该 EntityType 时返回空 Map；返回值不可修改, 是当前注册快照。</p>
     *
     * @param type 宿主实体类型
     * @return 部位 id 到部位定义的不可变有序 Map
     */
    public static Map<ResourceLocation, BodyPartDefinition> getAll(EntityType<?> type) {
        Objects.requireNonNull(type, "type");
        return partsOf(type);
    }

    /**
     * 判断某个 EntityType 是否至少注册了一个部位.
     *
     * @param type 宿主实体类型
     * @return 已注册至少一个部位时返回 true
     */
    public static boolean hasParts(EntityType<?> type) {
        Objects.requireNonNull(type, "type");
        return !partsOf(type).isEmpty();
    }

    /**
     * 计算某个 EntityType 的全部部位声明的碰撞箱总数（运行期实体 ID 预留用）.
     *
     * @param type 宿主实体类型
     * @return 该 EntityType 下所有部位定义的 boxCount 之和
     * @throws ArithmeticException 总数超出 int 范围
     */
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
