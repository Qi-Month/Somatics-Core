package top.matcha.somatics.api.damage;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.resources.ResourceLocation;

/**
 * 伤害通道的静态注册表, 内置 9 个标准通道, 使用方可注册自定义通道.
 *
 * <p>内置通道：{@code motion_value:slash/blunt/projectile}（物理）、
 * {@code somatics_core:generic_physical}（原版来源通用物理回退）与
 * {@code somatics_core:fire/water/thunder/ice/dragon}（属性）。通道定义只决定减伤算法类别
 * 与属性 id, 不属于具体怪物数值. 同一 id 重复注册抛 {@link IllegalStateException};
 * 注册表线程安全, 读取无锁, 返回的集合不可变.</p>
 */
public final class DamageChannelRegistry {

    /** 斩击物理通道 id. */
    public static final ResourceLocation SLASH = ResourceLocation.fromNamespaceAndPath("motion_value", "slash");
    /** 打击物理通道 id. */
    public static final ResourceLocation BLUNT = ResourceLocation.fromNamespaceAndPath("motion_value", "blunt");
    /** 弹射物理通道 id. */
    public static final ResourceLocation PROJECTILE = ResourceLocation.fromNamespaceAndPath("motion_value", "projectile");
    /** 原版来源通用物理回退通道 id（2026-12-28 裁定 P5-2 A）. */
    public static final ResourceLocation GENERIC_PHYSICAL = ResourceLocation.fromNamespaceAndPath("somatics_core", "generic_physical");
    /** 火属性通道 id. */
    public static final ResourceLocation FIRE = ResourceLocation.fromNamespaceAndPath("somatics_core", "fire");
    /** 水属性通道 id. */
    public static final ResourceLocation WATER = ResourceLocation.fromNamespaceAndPath("somatics_core", "water");
    /** 雷属性通道 id. */
    public static final ResourceLocation THUNDER = ResourceLocation.fromNamespaceAndPath("somatics_core", "thunder");
    /** 冰属性通道 id. */
    public static final ResourceLocation ICE = ResourceLocation.fromNamespaceAndPath("somatics_core", "ice");
    /** 龙属性通道 id. */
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

    /**
     * 注册一个伤害通道定义；定义自带的 id 必须与参数 id 一致.
     *
     * @param id         通道唯一 id
     * @param definition 通道定义
     * @throws NullPointerException  id 或 definition 为 null
     * @throws IllegalArgumentException definition.id 与 id 不一致
     * @throws IllegalStateException 该 id 已被注册（含内置通道）
     */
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

    /**
     * 按 id 查询伤害通道定义.
     *
     * @param id 通道 id
     * @return 通道定义；未注册时为空
     */
    public static Optional<DamageChannelDefinition> get(ResourceLocation id) {
        Objects.requireNonNull(id, "id");
        return Optional.ofNullable(REGISTRY.get().get(id));
    }

    /**
     * 判断某 id 是否已注册.
     *
     * @param id 通道 id
     * @return 已注册返回 true
     */
    public static boolean isRegistered(ResourceLocation id) {
        Objects.requireNonNull(id, "id");
        return REGISTRY.get().containsKey(id);
    }

    /**
     * 返回全部已注册通道定义的不可变有序快照（内置在前, 自定义按注册顺序）.
     *
     * @return 通道 id 到定义的不可变 Map
     */
    public static Map<ResourceLocation, DamageChannelDefinition> getAll() {
        return REGISTRY.get();
    }
}
