package top.matcha.somatics.api.modifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.damage.DamageChannelKind;

/**
 * 修正器链的纯计算工具：排序, 逐条应用与伤害通道匹配.
 *
 * <p>链按 priority 从小到大执行, 同优先级按输入集合的注册先后（输入顺序）执行；
 * 排序使用稳定排序, 因此同级修正器的相对顺序保持不变. 每条匹配到的修正器只应用一次.</p>
 */
public final class ModifierChain {

    private ModifierChain() {
    }

    /**
     * 对初始值依次应用一条修正器链.
     *
     * @param initialValue 初始值, 必须有限
     * @param modifiers    候选修正器（输入顺序即注册先后）, 允许为空
     * @return 链执行结果；不做范围夹取或非负截断
     * @throws IllegalArgumentException 初始值或中间结果非有限
     */
    public static double apply(double initialValue, Collection<ModifierEntry> modifiers) {
        Objects.requireNonNull(modifiers, "modifiers");
        if (!Double.isFinite(initialValue)) {
            throw new IllegalArgumentException("Modifier chain initial value must be finite, got " + initialValue);
        }
        List<ModifierEntry> ordered = new ArrayList<>(modifiers.size());
        for (ModifierEntry modifier : modifiers) {
            ordered.add(Objects.requireNonNull(modifier, "modifier"));
        }
        ordered.sort(Comparator.comparingInt(ModifierEntry::priority));
        double currentValue = initialValue;
        for (ModifierEntry modifier : ordered) {
            currentValue = modifier.operation().apply(currentValue, modifier.value());
            if (!Double.isFinite(currentValue)) {
                throw new IllegalArgumentException("Modifier chain produced a non-finite value at source "
                        + modifier.sourceId() + " key " + modifier.key());
            }
        }
        return currentValue;
    }

    /**
     * 收集与某个伤害通道匹配的受伤修正器.
     *
     * <p>匹配键为 all_damage、通道类别键（physical_damage/elemental_damage）、通道 id,
     * 以及条目的有效 elementId（若有）. 修正器按输入顺序（注册先后）返回, 每个输入项最多出现一次,
     * 即使其键同时承担多种角色（例如内置属性通道的 channelId 与 elementId 相同）.</p>
     *
     * @param modifiers 目标的全部受伤修正器（输入顺序即注册先后）
     * @param kind      通道类别
     * @param channelId 通道 id
     * @param elementId 条目的有效 elementId, 物理通道为 null
     * @return 匹配的修正器不可变列表（保持注册先后, 尚未按 priority 排序）
     */
    public static List<ModifierEntry> collectForChannel(Collection<ModifierEntry> modifiers, DamageChannelKind kind,
                                                        ResourceLocation channelId, @Nullable ResourceLocation elementId) {
        Objects.requireNonNull(modifiers, "modifiers");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(channelId, "channelId");
        Set<ResourceLocation> matchedKeys = new HashSet<>();
        matchedKeys.add(ModifierKeys.ALL_DAMAGE);
        matchedKeys.add(ModifierKeys.kindKey(kind));
        matchedKeys.add(channelId);
        if (elementId != null) {
            matchedKeys.add(elementId);
        }
        List<ModifierEntry> matched = new ArrayList<>();
        for (ModifierEntry modifier : modifiers) {
            ModifierEntry entry = Objects.requireNonNull(modifier, "modifier");
            if (matchedKeys.contains(entry.key())) {
                matched.add(entry);
            }
        }
        return List.copyOf(matched);
    }
}