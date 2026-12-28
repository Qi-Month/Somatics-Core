package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * 受击结算管线的伤害包输入, 由攻击方（MotionValue）或原版伤害适配器构造.
 *
 * <p>构造时校验：至少一个通道条目；条目非空且 channelId 不重复；accumulation 的键非空,
 * 值有限且 >= 0；attackForm 非空；attackTraits 元素非空. 通道列表, 积蓄表与攻击特性集合
 * 都防御性复制为不可变集合. 本类只承载数据, 不执行结算.</p>
 *
 * @param source       直接伤害来源实体, 可为 null
 * @param attacker     负责的攻击者实体, 可为 null
 * @param channels     分通道伤害条目, 非空且 channelId 互不重复
 * @param impact       冲击源参数, 可为 null
 * @param accumulation 异常/气绝/减气/骑乘等积蓄贡献, 可为空 Map
 * @param hitContext   命中上下文, 可为 null
 * @param deflection   弹刀输入, 可为 null（不进行弹刀判定）
 * @param dedupeKey    同一次伤害的去重标识, 可为 null（由管线以包实例身份兜底）
 * @param attackForm   攻击投递形态, 不可为 null；旧构造缺省 {@link AttackForm#UNSPECIFIED}
 * @param attackTraits 攻击特性标签集合（如箭矢, 贯通）, 不可为 null；旧构造缺省空集合
 */
public record DamagePacket(@Nullable Entity source,
                           @Nullable Entity attacker,
                           List<DamageChannelEntry> channels,
                           @Nullable ImpactSpec impact,
                           Map<ResourceLocation, Float> accumulation,
                           @Nullable HitContext hitContext,
                           @Nullable DeflectionSpec deflection,
                           @Nullable Object dedupeKey,
                           AttackForm attackForm,
                           Set<ResourceLocation> attackTraits) {

    public DamagePacket {
        Objects.requireNonNull(channels, "channels");
        if (channels.isEmpty()) {
            throw new IllegalArgumentException("DamagePacket must contain at least one damage channel entry");
        }
        List<DamageChannelEntry> channelCopy = new ArrayList<>(channels.size());
        Set<ResourceLocation> seenChannels = new HashSet<>();
        for (int index = 0; index < channels.size(); index++) {
            DamageChannelEntry entry = Objects.requireNonNull(channels.get(index), "channels[" + index + "]");
            if (!seenChannels.add(entry.channelId())) {
                throw new IllegalArgumentException("Duplicate damage channel id in packet: " + entry.channelId());
            }
            channelCopy.add(entry);
        }
        channels = List.copyOf(channelCopy);
        Objects.requireNonNull(accumulation, "accumulation");
        Map<ResourceLocation, Float> accumulationCopy = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Float> entry : accumulation.entrySet()) {
            ResourceLocation key = Objects.requireNonNull(entry.getKey(), "accumulation key");
            Float value = Objects.requireNonNull(entry.getValue(), "accumulation value for " + key);
            if (!Float.isFinite(value) || value < 0.0F) {
                throw new IllegalArgumentException("Accumulation contribution for " + key
                        + " must be finite and >= 0, got " + value);
            }
            accumulationCopy.put(key, value);
        }
        accumulation = Collections.unmodifiableMap(accumulationCopy);
        Objects.requireNonNull(attackForm, "attackForm");
        Objects.requireNonNull(attackTraits, "attackTraits");
        Set<ResourceLocation> traitCopy = new LinkedHashSet<>();
        for (ResourceLocation trait : attackTraits) {
            traitCopy.add(Objects.requireNonNull(trait, "attack trait"));
        }
        attackTraits = Collections.unmodifiableSet(traitCopy);
    }

    /**
     * 兼容旧构造：未指定攻击形态与攻击特性.
     */
    public DamagePacket(@Nullable Entity source, @Nullable Entity attacker, List<DamageChannelEntry> channels,
                        @Nullable ImpactSpec impact, Map<ResourceLocation, Float> accumulation,
                        @Nullable HitContext hitContext, @Nullable DeflectionSpec deflection,
                        @Nullable Object dedupeKey) {
        this(source, attacker, channels, impact, accumulation, hitContext, deflection, dedupeKey,
                AttackForm.UNSPECIFIED, Set.of());
    }

    /**
     * 构造不带冲击, 积蓄, 命中上下文, 弹刀与攻击形态信息的伤害包.
     *
     * @param source    直接伤害来源实体, 可为 null
     * @param attacker  负责的攻击者实体, 可为 null
     * @param channels  分通道伤害条目
     * @param dedupeKey 同一次伤害的去重标识, 可为 null
     * @return 伤害包
     */
    public static DamagePacket of(@Nullable Entity source, @Nullable Entity attacker,
                                  List<DamageChannelEntry> channels, @Nullable Object dedupeKey) {
        return new DamagePacket(source, attacker, channels, null, Map.of(), null, null, dedupeKey,
                AttackForm.UNSPECIFIED, Set.of());
    }

    /**
     * 构造带攻击形态与攻击特性的伤害包（冲击, 积蓄, 命中上下文与弹刀均为空）.
     *
     * @param source       直接伤害来源实体, 可为 null
     * @param attacker     负责的攻击者实体, 可为 null
     * @param channels     分通道伤害条目
     * @param dedupeKey    同一次伤害的去重标识, 可为 null
     * @param attackForm   攻击投递形态
     * @param attackTraits 攻击特性标签集合
     * @return 伤害包
     */
    public static DamagePacket of(@Nullable Entity source, @Nullable Entity attacker,
                                  List<DamageChannelEntry> channels, @Nullable Object dedupeKey,
                                  AttackForm attackForm, Set<ResourceLocation> attackTraits) {
        return new DamagePacket(source, attacker, channels, null, Map.of(), null, null, dedupeKey,
                attackForm, attackTraits);
    }
}