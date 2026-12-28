package top.matcha.somatics.api.parts;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;

/**
 * 部位的一个破坏阶段：阶段耐久、阶段耗尽时的破坏行为、可选的残肢实体类型与可选的肉质覆盖表.
 *
 * <p>部位按阶段顺序破坏；耐久必须是有限正数。残肢实体只对 {@link BreakBehavior#SEVER} 有意义,
 * {@link BreakBehavior#BREAK} 阶段携带非空残肢实体视为非法配置, 在注册期直接拒绝。
 * SEVER 阶段可以不指定残肢实体类型, 此时由使用方在部位事件里自行处理残肢。</p>
 *
 * @param durability    阶段满耐久, 必须是有限正数
 * @param behavior      阶段耗尽时的破坏行为
 * @param severedEntity SEVER 阶段的残肢实体类型, 可为 null
 * @param hitzoneOverrides 进入该阶段时覆盖基础肉质表的条目（键为伤害类型标签, 值 0..100）；未覆盖的键回退基础表, 默认空 Map
 */
public record BreakStage(float durability, BreakBehavior behavior, @Nullable EntityType<?> severedEntity,
                         Map<ResourceLocation, Integer> hitzoneOverrides) {

    public BreakStage {
        if (!Float.isFinite(durability) || durability <= 0.0F) {
            throw new IllegalArgumentException("Break stage durability must be finite and > 0, got " + durability);
        }
        Objects.requireNonNull(behavior, "behavior");
        if (behavior == BreakBehavior.BREAK && severedEntity != null) {
            throw new IllegalArgumentException("BREAK stage must not specify a severed entity type");
        }
        Objects.requireNonNull(hitzoneOverrides, "hitzoneOverrides");
        Map<ResourceLocation, Integer> overrideCopy = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Integer> entry : hitzoneOverrides.entrySet()) {
            ResourceLocation channelKey = Objects.requireNonNull(entry.getKey(), "hitzone override key");
            Integer value = Objects.requireNonNull(entry.getValue(), "hitzone override value for " + channelKey);
            if (value < BodyPartDefinition.MIN_HITZONE || value > BodyPartDefinition.MAX_HITZONE) {
                throw new IllegalArgumentException("Hitzone override for " + channelKey + " on break stage must be within "
                        + BodyPartDefinition.MIN_HITZONE + ".." + BodyPartDefinition.MAX_HITZONE + ", got " + value);
            }
            overrideCopy.put(channelKey, value);
        }
        hitzoneOverrides = Collections.unmodifiableMap(overrideCopy);
    }

    /**
     * 构造一个不指定阶段肉质覆盖表的阶段.
     */
    public BreakStage(float durability, BreakBehavior behavior, @Nullable EntityType<?> severedEntity) {
        this(durability, behavior, severedEntity, Map.of());
    }

    /**
     * 构造一个不指定残肢实体的阶段.
     */
    public BreakStage(float durability, BreakBehavior behavior) {
        this(durability, behavior, null, Map.of());
    }
}
