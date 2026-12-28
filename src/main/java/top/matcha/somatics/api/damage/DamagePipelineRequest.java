package top.matcha.somatics.api.damage;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ShieldState;

/**
 * 纯 Java 受击管线请求：不持有实体或世界引用, 由 {@link DamageResolver} 或其运行期适配器组装.
 *
 * <p>本体命中：{@code shieldTarget=false}; 若 {@code shield} 为 {@link top.matcha.somatics.api.shield.ImmunityShieldState},
 * 在 SHIELD 阶段判定整击无效; 耐久护盾状态不会拦截本体命中（液纱与本体命中由攻击侧分别提交）.
 * 耐久护盾命中：{@code shieldTarget=true}, {@code shield} 必须是 {@link DurabilityShieldState},
 * 无本体部位, {@code boxIndex} 为护盾碰撞箱下标. 预览通过 {@link #preview()} 复制为 {@code preview=true}.</p>
 *
 * @param packet            伤害包
 * @param targetId          目标实体 UUID
 * @param targetInput       宿主（或命中部位）数值快照；耐久护盾命中时其肉质表会被护盾自身肉质表替换
 * @param hitPartId         命中部位 id；本体无部位或耐久护盾命中时为 null
 * @param boxIndex          命中的碰撞箱下标：本体部位或护盾碰撞箱；无碰撞箱为 -1
 * @param partTags          部位标签；无部位命中为空集
 * @param partStageBefore   部位命中前阶段下标；无部位命中为 -1
 * @param partBrokenBefore  部位命中前是否已完全破坏
 * @param partSeveredBefore 部位命中前是否已失活
 * @param shield            目标当前护盾快照, 可为 null
 * @param shieldTarget      本次是否显式命中耐久护盾
 * @param preview           是否只做预测（不改状态, 不登记去重, 不发布事件）
 */
public record DamagePipelineRequest(DamagePacket packet,
                                    UUID targetId,
                                    DamageCalculationInput targetInput,
                                    @Nullable ResourceLocation hitPartId,
                                    int boxIndex,
                                    Set<ResourceLocation> partTags,
                                    int partStageBefore,
                                    boolean partBrokenBefore,
                                    boolean partSeveredBefore,
                                    @Nullable ShieldState shield,
                                    boolean shieldTarget,
                                    boolean preview) {

    public DamagePipelineRequest {
        Objects.requireNonNull(packet, "packet");
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(targetInput, "targetInput");
        Objects.requireNonNull(partTags, "partTags");
        Set<ResourceLocation> tagCopy = new LinkedHashSet<>();
        for (ResourceLocation tag : partTags) {
            tagCopy.add(Objects.requireNonNull(tag, "part tag"));
        }
        partTags = Collections.unmodifiableSet(tagCopy);
        if (shieldTarget) {
            if (!(shield instanceof DurabilityShieldState)) {
                throw new IllegalArgumentException("shieldTarget request requires a DurabilityShieldState");
            }
            DurabilityShieldState durability = (DurabilityShieldState) shield;
            if (hitPartId != null) {
                throw new IllegalArgumentException("Durability shield hit must not specify a body part id");
            }
            if (boxIndex < 0 || boxIndex >= durability.spec().boxCount()) {
                throw new IllegalArgumentException("Shield boxIndex " + boxIndex + " out of range 0.."
                        + (durability.spec().boxCount() - 1));
            }
            partTags = Set.of();
            partStageBefore = -1;
            partBrokenBefore = false;
            partSeveredBefore = false;
        } else if (hitPartId == null) {
            if (boxIndex != -1) {
                throw new IllegalArgumentException("Body hit without part id must use boxIndex=-1, got " + boxIndex);
            }
            if (partStageBefore != -1 || partBrokenBefore || partSeveredBefore) {
                throw new IllegalArgumentException("Body hit without part id must not carry part stage state");
            }
            partTags = Set.of();
        } else {
            if (boxIndex < 0) {
                throw new IllegalArgumentException("Body part hit requires boxIndex >= 0, got " + boxIndex);
            }
            if (partStageBefore < 0) {
                throw new IllegalArgumentException("Body part hit requires partStageBefore >= 0, got " + partStageBefore);
            }
        }
    }

    /** 构造无部位, 无护盾的本体命中请求. */
    public static DamagePipelineRequest body(DamagePacket packet, UUID targetId, DamageCalculationInput targetInput) {
        return new DamagePipelineRequest(packet, targetId, targetInput, null, -1, Set.of(), -1, false, false,
                null, false, false);
    }

    /** 构造带当前护盾快照的无部位本体命中请求. */
    public static DamagePipelineRequest bodyWithShield(DamagePacket packet, UUID targetId,
                                                       DamageCalculationInput targetInput,
                                                       @Nullable ShieldState shield) {
        return new DamagePipelineRequest(packet, targetId, targetInput, null, -1, Set.of(), -1, false, false,
                shield, false, false);
    }

    /** 构造命中本体部位的请求（阶段从 0 开始, 未破坏未失活, 无护盾）. */
    public static DamagePipelineRequest bodyPart(DamagePacket packet, UUID targetId,
                                                 DamageCalculationInput targetInput,
                                                 ResourceLocation hitPartId, int boxIndex, Set<ResourceLocation> partTags) {
        return new DamagePipelineRequest(packet, targetId, targetInput, hitPartId, boxIndex, partTags, 0,
                false, false, null, false, false);
    }

    /** 构造耐久护盾命中请求. */
    public static DamagePipelineRequest shieldHit(DamagePacket packet, UUID targetId,
                                                  DamageCalculationInput hostInput,
                                                  DurabilityShieldState shield, int shieldBoxIndex) {
        return new DamagePipelineRequest(packet, targetId, hostInput, null, shieldBoxIndex, Set.of(), -1, false,
                false, shield, true, false);
    }

    /** 返回替换护盾快照后的请求副本. */
    public DamagePipelineRequest withShield(@Nullable ShieldState newShield) {
        return new DamagePipelineRequest(packet, targetId, targetInput, hitPartId, boxIndex, partTags, partStageBefore,
                partBrokenBefore, partSeveredBefore, newShield, shieldTarget, preview);
    }

    /** 返回预览请求副本（preview=true）. */
    public DamagePipelineRequest asPreview() {
        if (preview) {
            return this;
        }
        return new DamagePipelineRequest(packet, targetId, targetInput, hitPartId, boxIndex, partTags, partStageBefore,
                partBrokenBefore, partSeveredBefore, shield, shieldTarget, true);
    }
}