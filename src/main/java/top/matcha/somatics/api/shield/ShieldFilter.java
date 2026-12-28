package top.matcha.somatics.api.shield;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.damage.AttackForm;
import top.matcha.somatics.api.damage.DamageChannelDefinition;
import top.matcha.somatics.api.damage.DamageChannelEntry;
import top.matcha.somatics.api.damage.DamageChannelKind;
import top.matcha.somatics.api.damage.DamageChannelRegistry;
import top.matcha.somatics.api.damage.DamagePacket;

/**
 * 免伤屏障的命中匹配条件.
 *
 * <p>每个字段内部是“任一满足”, 字段之间是“且”; 空集合表示该字段不设限制. 通道级字段
 * （channels, kinds, elements, damageTypeTags）只要伤害包中有一个通道同时满足全部非空通道条件,
 * 整次命中即视为匹配（整击无效, 而非仅无效某个通道）. 攻击级字段（attackForms, attackTraits）
 * 对整次攻击判定.</p>
 *
 * @param channels       允许的通道 id; 空 = 任意通道
 * @param kinds          允许的通道种类; 空 = 物理与属性均可
 * @param elements       允许的属性 id（按条目的有效 elementId 匹配）; 空 = 任意或物理
 * @param damageTypeTags 允许的伤害类型标签（按条目 damageTypeTag 匹配）; 空 = 任意
 * @param attackForms    允许的攻击投递形态; 空 = 任意形态（含 UNSPECIFIED）
 * @param attackTraits   要求的攻击特性标签（与伤害包 attackTraits 有交集即可）; 空 = 不要求
 */
public record ShieldFilter(Set<ResourceLocation> channels,
                           Set<DamageChannelKind> kinds,
                           Set<ResourceLocation> elements,
                           Set<ResourceLocation> damageTypeTags,
                           Set<AttackForm> attackForms,
                           Set<ResourceLocation> attackTraits) {

    /** 不设任何限制, 匹配所有命中. */
    public static final ShieldFilter ALL = new ShieldFilter(Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), Set.of());

    public ShieldFilter {
        channels = copyIds(channels, "channels");
        kinds = copyKinds(kinds, "kinds");
        elements = copyIds(elements, "elements");
        damageTypeTags = copyIds(damageTypeTags, "damageTypeTags");
        attackForms = copyForms(attackForms, "attackForms");
        attackTraits = copyIds(attackTraits, "attackTraits");
    }

    /**
     * 判断一次命中是否满足本筛选条件.
     *
     * @param packet 伤害包
     * @return 满足全部非空条件返回 true
     */
    public boolean matches(DamagePacket packet) {
        Objects.requireNonNull(packet, "packet");
        if (!attackForms.isEmpty() && !attackForms.contains(packet.attackForm())) {
            return false;
        }
        if (!attackTraits.isEmpty() && Collections.disjoint(attackTraits, packet.attackTraits())) {
            return false;
        }
        boolean hasChannelCriteria = !channels.isEmpty() || !kinds.isEmpty()
                || !elements.isEmpty() || !damageTypeTags.isEmpty();
        if (!hasChannelCriteria) {
            return true;
        }
        for (DamageChannelEntry entry : packet.channels()) {
            if (matchesChannel(entry)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesChannel(DamageChannelEntry entry) {
        if (!channels.isEmpty() && !channels.contains(entry.channelId())) {
            return false;
        }
        if (!damageTypeTags.isEmpty() && !damageTypeTags.contains(entry.damageTypeTag())) {
            return false;
        }
        if (!elements.isEmpty()) {
            ResourceLocation element = entry.effectiveElementId();
            if (element == null || !elements.contains(element)) {
                return false;
            }
        }
        if (!kinds.isEmpty()) {
            DamageChannelDefinition definition = DamageChannelRegistry.get(entry.channelId()).orElse(null);
            if (definition == null || !kinds.contains(definition.kind())) {
                return false;
            }
        }
        return true;
    }

    private static Set<ResourceLocation> copyIds(Set<ResourceLocation> source, String name) {
        Objects.requireNonNull(source, name);
        Set<ResourceLocation> copy = new LinkedHashSet<>();
        for (ResourceLocation id : source) {
            copy.add(Objects.requireNonNull(id, name + " element"));
        }
        return Collections.unmodifiableSet(copy);
    }

    private static Set<DamageChannelKind> copyKinds(Set<DamageChannelKind> source, String name) {
        Objects.requireNonNull(source, name);
        Set<DamageChannelKind> copy = EnumSet.noneOf(DamageChannelKind.class);
        for (DamageChannelKind kind : source) {
            copy.add(Objects.requireNonNull(kind, name + " element"));
        }
        return Collections.unmodifiableSet(copy);
    }

    private static Set<AttackForm> copyForms(Set<AttackForm> source, String name) {
        Objects.requireNonNull(source, name);
        Set<AttackForm> copy = EnumSet.noneOf(AttackForm.class);
        for (AttackForm form : source) {
            copy.add(Objects.requireNonNull(form, name + " element"));
        }
        return Collections.unmodifiableSet(copy);
    }
}