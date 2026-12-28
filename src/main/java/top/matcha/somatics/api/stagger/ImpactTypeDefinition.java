package top.matcha.somatics.api.stagger;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 可扩展冲击类型（特殊硬直种类）的注册定义.
 *
 * @param priority      类型优先级, 数值越大越优先；同类型内再比较冲击等级 1..5
 * @param resistanceKey 该类型额外使用的抗性修正键, 可为 null；通用 stagger_resistance 始终生效
 */
public record ImpactTypeDefinition(int priority, @Nullable ResourceLocation resistanceKey) {

    public boolean hasSpecificResistance() {
        return resistanceKey != null;
    }
}