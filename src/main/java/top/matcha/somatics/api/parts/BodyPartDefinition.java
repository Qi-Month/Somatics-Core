package top.matcha.somatics.api.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 一个怪物部位的不可变定义, 由使用方在注册时提供.
 *
 * <p>字段语义：</p>
 * <ul>
 *     <li>{@code id}：部位 id, 作用域为所属 EntityType, 同一 EntityType 内唯一；</li>
 *     <li>{@code hitzones}：按伤害类型标签索引的肉质百分比表, 每项取值 0..100（0 表示该通道不造成伤害）；
 *         查询未配置的类型时使用默认肉质 {@value #DEFAULT_HITZONE}；</li>
 *     <li>{@code stages}：按顺序推进的破坏阶段列表, 允许为空（空列表表示不可破坏部位）；</li>
 *     <li>{@code boxCount}：碰撞箱数量, 注册时定死, 运行期只改位置与尺寸；</li>
 *     <li>{@code positioner}：部位位置回调；</li>
 *     <li>{@code tags}：使用方部位标签集合, 供命中与事件读取。</li>
 * </ul>
 *
 * <p>所有集合均在构造时做防御性复制并包装为不可变集合; 任一校验失败都会抛出异常且不产生半成品定义。
 * 本库不内置具体肉质数值。</p>
 *
 * @see BodyPartRegistry
 */
public record BodyPartDefinition(
        ResourceLocation id,
        Map<ResourceLocation, Integer> hitzones,
        List<BreakStage> stages,
        int boxCount,
        PartPositioner positioner,
        Set<ResourceLocation> tags) {

    /** 未配置或未匹配到伤害类型标签时使用的默认肉质百分比. */
    public static final int DEFAULT_HITZONE = 100;
    /** 肉质百分比下限；0 表示该通道不造成伤害. */
    public static final int MIN_HITZONE = 0;
    /** 肉质百分比上限. */
    public static final int MAX_HITZONE = 100;

    public BodyPartDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(hitzones, "hitzones");
        Objects.requireNonNull(stages, "stages");
        Objects.requireNonNull(positioner, "positioner");
        Objects.requireNonNull(tags, "tags");
        if (boxCount < 1) {
            throw new IllegalArgumentException("Body part " + id + " must declare at least one collision box, got " + boxCount);
        }

        Map<ResourceLocation, Integer> hitzoneCopy = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Integer> entry : hitzones.entrySet()) {
            ResourceLocation damageTypeTag = Objects.requireNonNull(entry.getKey(), "hitzone damage type tag");
            Integer value = Objects.requireNonNull(entry.getValue(), "hitzone value for " + damageTypeTag);
            if (value < MIN_HITZONE || value > MAX_HITZONE) {
                throw new IllegalArgumentException("Hitzone for " + damageTypeTag + " on body part " + id
                        + " must be within " + MIN_HITZONE + ".." + MAX_HITZONE + ", got " + value);
            }
            hitzoneCopy.put(damageTypeTag, value);
        }
        hitzones = Collections.unmodifiableMap(hitzoneCopy);

        List<BreakStage> stageCopy = new ArrayList<>(stages.size());
        for (BreakStage stage : stages) {
            stageCopy.add(Objects.requireNonNull(stage, "break stage"));
        }
        stages = List.copyOf(stageCopy);

        Set<ResourceLocation> tagCopy = new LinkedHashSet<>();
        for (ResourceLocation tag : tags) {
            tagCopy.add(Objects.requireNonNull(tag, "part tag"));
        }
        tags = Collections.unmodifiableSet(tagCopy);
    }

    /**
     * 查询该部位对某个伤害类型标签的肉质百分比.
     *
     * @param damageTypeTag 伤害类型标签 id；为 null 或未配置时返回 {@value #DEFAULT_HITZONE}
     * @return 0..100 的肉质百分比, 0 表示该通道不造成伤害
     */
    public int hitzoneFor(@Nullable ResourceLocation damageTypeTag) {
        if (damageTypeTag == null) {
            return DEFAULT_HITZONE;
        }
        return hitzones.getOrDefault(damageTypeTag, DEFAULT_HITZONE);
    }

    /**
     * 空阶段列表表示不可破坏部位.
     *
     * @return 是否没有任何破坏阶段
     */
    public boolean unbreakable() {
        return stages.isEmpty();
    }
}
