package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 一个伤害通道的注册定义：通道 id、减伤算法类别与可选的属性 id.
 *
 * <p>物理通道不得指定属性 id；属性通道的属性 id 可在定义中给出, 也可留空并由每个
 * {@link DamageChannelEntry} 单独提供（伤害包条目校验时要求二者至少一个有值）。
 * 通道定义只登记算法分类, 不含任何具体怪物肉质或数值.</p>
 *
 * @param id        通道唯一 id
 * @param kind      减伤算法类别
 * @param elementId 属性 id, 物理通道必须为 null, 属性通道可为 null（由条目补充）
 */
public record DamageChannelDefinition(ResourceLocation id,
                                      DamageChannelKind kind,
                                      @Nullable ResourceLocation elementId) {

    public DamageChannelDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(kind, "kind");
        if (kind == DamageChannelKind.PHYSICAL && elementId != null) {
            throw new IllegalArgumentException("Physical damage channel must not specify an elementId: " + id);
        }
    }
}
