package top.matcha.somatics.api.parts;

import java.util.Objects;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;

/**
 * 部位的一个破坏阶段：阶段耐久、阶段耗尽时的破坏行为, 以及可选的残肢实体类型.
 *
 * <p>部位按阶段顺序破坏；耐久必须是有限正数。残肢实体只对 {@link BreakBehavior#SEVER} 有意义,
 * {@link BreakBehavior#BREAK} 阶段携带非空残肢实体视为非法配置, 在注册期直接拒绝。
 * SEVER 阶段可以不指定残肢实体类型, 此时由使用方在部位事件里自行处理残肢。</p>
 *
 * @param durability    阶段满耐久, 必须是有限正数
 * @param behavior      阶段耗尽时的破坏行为
 * @param severedEntity SEVER 阶段的残肢实体类型, 可为 null
 */
public record BreakStage(float durability, BreakBehavior behavior, @Nullable EntityType<?> severedEntity) {

    public BreakStage {
        if (!Float.isFinite(durability) || durability <= 0.0F) {
            throw new IllegalArgumentException("Break stage durability must be finite and > 0, got " + durability);
        }
        Objects.requireNonNull(behavior, "behavior");
        if (behavior == BreakBehavior.BREAK && severedEntity != null) {
            throw new IllegalArgumentException("BREAK stage must not specify a severed entity type");
        }
    }

    /**
     * 构造一个不指定残肢实体的阶段.
     */
    public BreakStage(float durability, BreakBehavior behavior) {
        this(durability, behavior, null);
    }
}
