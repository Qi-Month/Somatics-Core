package top.matcha.somatics.api.damage;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.shield.ProjectileDisposition;
import top.matcha.somatics.api.shield.ShieldType;

/**
 * 一次受击结算的不可变回执.
 *
 * <p>{@code finalDamage} 为本体各通道最终整数伤害之和; 耐久护盾命中或免伤屏障整击无效时为 0.
 * {@code totalHealthDamage} 在第 4 步纯管线中为占位预测值（正常本体命中等于 finalDamage, 无效/取消/护盾命中为 0）,
 * 第 5 步接入原版生命流程后改为实际掉血.</p>
 *
 * @param outcome                   结果种类
 * @param finalDamage               本体最终伤害（float 载体, 值为整数和）
 * @param totalHealthDamage         宿主生命伤害（第 4 步占位预测）
 * @param invalidated               本次调用是否未提交任何伤害类副作用
 * @param partId                    命中部位 id；无部位命中为 null
 * @param boxIndex                  命中的碰撞箱下标；无部位命中为 -1, 耐久护盾命中为护盾碰撞箱下标
 * @param partTags                  部位标签；无部位命中为空集
 * @param stageBefore               部位命中前阶段下标；无部位命中为 -1
 * @param stageAfter                部位命中后阶段下标；第 4 步占位等于 stageBefore
 * @param broken                    本次是否使部位首次完全破坏；第 4 步占位 false
 * @param severed                   部位是否处于 SEVER 失活状态；无部位命中为 false
 * @param deflected                 是否弹刀（DEFLECTION 阶段）
 * @param staggerLevel              硬直等级；本次未造成硬直/无效/取消时为 null
 * @param channels                  分通道回执（保持输入通道顺序）
 * @param shieldSourceId            发生交互的护盾来源 id；未交互为 null
 * @param shieldType                发生交互的护盾类型；未交互为 null
 * @param shieldInvalidated         免伤屏障是否令整击无效
 * @param projectileDeflected       是否拦截到投射物
 * @param projectileDisposition     拦截投射物的处置方式；无拦截为 null
 * @param shieldHit                 是否命中耐久护盾部位
 * @param shieldDurabilityDamage    实际扣除的护盾耐久
 * @param shieldOverkill            超出护盾剩余耐久的过量伤害（不转嫁本体）
 * @param shieldRemainingDurability 命中后护盾剩余耐久（未命中耐久护盾为 0）
 * @param shieldBroken              本次命中是否打碎护盾
 * @param accumulations             积蓄处理结果（第 4 步占位：本次输入贡献）
 * @param triggeredStates           本次触发的状态 id 集合（第 4 步占位为空）
 * @param flags                     结果/表现标志
 */
public record HitReceipt(ResolutionOutcome outcome,
                         float finalDamage,
                         float totalHealthDamage,
                         boolean invalidated,
                         @Nullable ResourceLocation partId,
                         int boxIndex,
                         Set<ResourceLocation> partTags,
                         int stageBefore,
                         int stageAfter,
                         boolean broken,
                         boolean severed,
                         boolean deflected,
                         @Nullable ImpactLevel staggerLevel,
                         Map<ResourceLocation, ChannelReceipt> channels,
                         @Nullable ResourceLocation shieldSourceId,
                         @Nullable ShieldType shieldType,
                         boolean shieldInvalidated,
                         boolean projectileDeflected,
                         @Nullable ProjectileDisposition projectileDisposition,
                         boolean shieldHit,
                         double shieldDurabilityDamage,
                         double shieldOverkill,
                         double shieldRemainingDurability,
                         boolean shieldBroken,
                         Map<ResourceLocation, Float> accumulations,
                         Set<ResourceLocation> triggeredStates,
                         Set<ResourceLocation> flags) {

    public HitReceipt {
        Objects.requireNonNull(outcome, "outcome");
        requireNonNegativeFinite(finalDamage, "finalDamage");
        requireNonNegativeFinite(totalHealthDamage, "totalHealthDamage");
        Objects.requireNonNull(partTags, "partTags");
        Set<ResourceLocation> tagCopy = new LinkedHashSet<>();
        for (ResourceLocation tag : partTags) {
            tagCopy.add(Objects.requireNonNull(tag, "part tag"));
        }
        partTags = Collections.unmodifiableSet(tagCopy);
        Objects.requireNonNull(channels, "channels");
        Map<ResourceLocation, ChannelReceipt> channelCopy = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, ChannelReceipt> entry : channels.entrySet()) {
            ResourceLocation key = Objects.requireNonNull(entry.getKey(), "channel receipt key");
            ChannelReceipt value = Objects.requireNonNull(entry.getValue(), "channel receipt value for " + key);
            if (!key.equals(value.channelId())) {
                throw new IllegalArgumentException("Channel receipt key " + key + " does not match " + value.channelId());
            }
            channelCopy.put(key, value);
        }
        channels = Collections.unmodifiableMap(channelCopy);
        requireNonNegativeFinite(shieldDurabilityDamage, "shieldDurabilityDamage");
        requireNonNegativeFinite(shieldOverkill, "shieldOverkill");
        requireNonNegativeFinite(shieldRemainingDurability, "shieldRemainingDurability");
        if (!shieldHit && (shieldDurabilityDamage != 0.0D || shieldOverkill != 0.0D
                || shieldRemainingDurability != 0.0D || shieldBroken)) {
            throw new IllegalArgumentException("Shield durability fields require shieldHit=true");
        }
        if (projectileDeflected != (projectileDisposition != null)) {
            throw new IllegalArgumentException("projectileDeflected requires matching projectileDisposition");
        }
        Objects.requireNonNull(accumulations, "accumulations");
        Map<ResourceLocation, Float> accumulationCopy = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Float> entry : accumulations.entrySet()) {
            ResourceLocation key = Objects.requireNonNull(entry.getKey(), "accumulation key");
            Float value = Objects.requireNonNull(entry.getValue(), "accumulation value for " + key);
            if (!Float.isFinite(value) || value < 0.0F) {
                throw new IllegalArgumentException("Accumulation result for " + key + " must be finite and >= 0, got " + value);
            }
            accumulationCopy.put(key, value);
        }
        accumulations = Collections.unmodifiableMap(accumulationCopy);
        Objects.requireNonNull(triggeredStates, "triggeredStates");
        Set<ResourceLocation> stateCopy = new LinkedHashSet<>();
        for (ResourceLocation state : triggeredStates) {
            stateCopy.add(Objects.requireNonNull(state, "triggered state"));
        }
        triggeredStates = Collections.unmodifiableSet(stateCopy);
        Objects.requireNonNull(flags, "flags");
        Set<ResourceLocation> flagCopy = new LinkedHashSet<>();
        for (ResourceLocation flag : flags) {
            flagCopy.add(Objects.requireNonNull(flag, "result flag"));
        }
        flags = Collections.unmodifiableSet(flagCopy);
    }

    private static void requireNonNegativeFinite(double value, String name) {
        if (!Double.isFinite(value) || value < 0.0D) {
            throw new IllegalArgumentException(name + " must be finite and >= 0, got " + value);
        }
    }
}