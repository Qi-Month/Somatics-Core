package top.matcha.somatics.api.parts;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * 一个部位的只读运行期状态快照, 服务端与客户端均可通过 {@link PartQueryApi} 读取.
 *
 * @param partId               部位 id
 * @param stageIndex           当前阶段下标；完全破坏/失活时等于 stageCount
 * @param stageCount           阶段总数；0 表示不可破坏部位
 * @param durability           当前阶段剩余耐久
 * @param stageMaxDurability   当前阶段满耐久；无当前阶段时为 0
 * @param durabilityPercent    当前阶段耐久百分比 0..1；不可破坏部位为 1
 * @param broken               是否已完全破坏（阶段耗尽）
 * @param severed              是否已失活切断
 * @param enabled              宿主存活且部位启用、未失活
 * @param pickable             当前是否可被命中（含本 tick 碰撞箱有效性）
 * @param breakable            是否允许阶段耐久扣减与破坏（可破坏性开关）
 * @param boxCount             该部位的碰撞箱数量
 * @param tags                 使用方部位标签（不可变副本）
 */
public record PartSnapshot(
        ResourceLocation partId,
        int stageIndex,
        int stageCount,
        float durability,
        float stageMaxDurability,
        float durabilityPercent,
        boolean broken,
        boolean severed,
        boolean enabled,
        boolean pickable,
        boolean breakable,
        int boxCount,
        Set<ResourceLocation> tags) {

    public PartSnapshot {
        Objects.requireNonNull(partId, "partId");
        Objects.requireNonNull(tags, "tags");
        Set<ResourceLocation> copy = new LinkedHashSet<>();
        for (ResourceLocation tag : tags) {
            copy.add(Objects.requireNonNull(tag, "tag"));
        }
        tags = Collections.unmodifiableSet(copy);
    }
}
