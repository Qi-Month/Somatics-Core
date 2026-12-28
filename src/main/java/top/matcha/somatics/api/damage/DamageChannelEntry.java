package top.matcha.somatics.api.damage;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 伤害包中的一个分通道条目：通道 id、原始伤害、肉质标签与减伤标志.
 *
 * <p>构造时校验通道已注册, rawDamage 有限且非负, 标志无 null 且 FIXED 与
 * PERCENT_MAX_HEALTH 互斥; 集合防御性复制为不可变集合. 属性通道的有效属性 id 由条目自身的
 * elementId 优先, 其次取通道定义中的 elementId; 物理通道不得指定 elementId.</p>
 *
 * @param channelId     已注册的伤害通道 id
 * @param rawDamage     该通道原始伤害, 有限且 >= 0
 * @param damageTypeTag 在部位肉质表中查找的伤害类型标签 id
 * @param elementId     可选的属性 id 覆盖, 仅属性通道可用
 * @param flags         该通道的减伤/护盾标志集合
 */
public record DamageChannelEntry(ResourceLocation channelId,
                                 float rawDamage,
                                 ResourceLocation damageTypeTag,
                                 @Nullable ResourceLocation elementId,
                                 Set<DamageFlag> flags) {

    public DamageChannelEntry {
        Objects.requireNonNull(channelId, "channelId");
        if (!Float.isFinite(rawDamage) || rawDamage < 0.0F) {
            throw new IllegalArgumentException("Damage channel rawDamage must be finite and >= 0, got " + rawDamage);
        }
        Objects.requireNonNull(damageTypeTag, "damageTypeTag");
        Objects.requireNonNull(flags, "flags");
        Set<DamageFlag> flagCopy = EnumSet.noneOf(DamageFlag.class);
        for (DamageFlag flag : flags) {
            flagCopy.add(Objects.requireNonNull(flag, "damage flag"));
        }
        flags = Collections.unmodifiableSet(flagCopy);
        if (flags.contains(DamageFlag.FIXED) && flags.contains(DamageFlag.PERCENT_MAX_HEALTH)) {
            throw new IllegalArgumentException("FIXED and PERCENT_MAX_HEALTH flags are mutually exclusive for " + channelId);
        }
        DamageChannelDefinition definition = DamageChannelRegistry.get(channelId)
                .orElseThrow(() -> new IllegalArgumentException("Unregistered damage channel: " + channelId));
        if (definition.kind() == DamageChannelKind.PHYSICAL && elementId != null) {
            throw new IllegalArgumentException("Physical damage channel entry must not specify an elementId: " + channelId);
        }
        if (definition.kind() == DamageChannelKind.ELEMENTAL && elementId == null && definition.elementId() == null) {
            throw new IllegalArgumentException("Elemental damage channel entry needs an elementId: " + channelId);
        }
    }

    /**
     * 返回该条目结算时应使用的属性 id；物理通道返回 null.
     *
     * @return 条目覆盖的属性 id, 或通道定义中的属性 id；物理通道为 null
     */
    @Nullable
    public ResourceLocation effectiveElementId() {
        if (elementId != null) {
            return elementId;
        }
        return DamageChannelRegistry.get(channelId).map(DamageChannelDefinition::elementId).orElse(null);
    }
}
