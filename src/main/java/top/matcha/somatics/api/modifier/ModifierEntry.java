package top.matcha.somatics.api.modifier;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/**
 * 一条修正器的不可变记录（添加时的描述或读取时的快照）.
 *
 * <p>修正器由 {@code (target, key, sourceId)} 唯一确定；同一目标、同一键、同一来源再次添加时
 * 覆盖旧记录并重置时长. 执行顺序按 {@code priority} 从小到大, 同优先级按注册先后.</p>
 *
 * <p>{@code durationTicks} 的语义: 负数表示永久直到手动移除；0 表示在当前服务端 tick 结束后移除
 * （当前 tick 内仍生效）；正数表示持续的服务端 tick 数. 添加时传入期望时长, 读取快照时为剩余时长.</p>
 *
 * @param sourceId      来源 id（同一目标与键下唯一标识一条修正器）
 * @param key           作用键: 防御/耐性键或受伤修正键, 含义由所属 API 决定
 * @param operation     运算方式
 * @param value         运算数值, 必须有限
 * @param priority      执行优先级, 数值越小越先执行
 * @param durationTicks 持续时长（负数永久, 0 当前 tick 末到期, 正数 tick 数）
 */
public record ModifierEntry(ResourceLocation sourceId,
                            ResourceLocation key,
                            ModifierOperation operation,
                            double value,
                            int priority,
                            int durationTicks) {

    public ModifierEntry {
        Objects.requireNonNull(sourceId, "sourceId");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(operation, "operation");
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("Modifier value must be finite, got " + value);
        }
    }

    /**
     * 判断该修正器当前是否永久有效.
     *
     * @return durationTicks 为负数时返回 true
     */
    public boolean isPermanent() {
        return durationTicks < 0;
    }
}