package top.matcha.somatics.api.parts;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.common.parts.BodyPartEntity;
import top.matcha.somatics.common.parts.PartAttachment;
import top.matcha.somatics.common.parts.PartAttachments;

/**
 * 部位运行期的通用只读查询 API（客户端与服务端共用）.
 *
 * <p>服务端读取权威状态；客户端读取本库通过 SimpleChannel 同步到客户端的快照状态。
 * 未注册部位的宿主返回空结果。返回的集合与快照均不可变。</p>
 */
public final class PartQueryApi {

    private PartQueryApi() {
    }

    /**
     * 查询指定部位的运行期状态快照.
     *
     * @param host   宿主实体
     * @param partId 部位 id
     * @return 状态快照；宿主未注册该部位或尚未挂载时为空
     */
    public static Optional<PartSnapshot> getState(LivingEntity host, ResourceLocation partId) {
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(partId, "partId");
        PartAttachment attachment = PartAttachments.get(host);
        return attachment == null ? Optional.empty() : attachment.snapshot(partId);
    }

    /**
     * 查询宿主全部部位的运行期状态快照, 按注册顺序排列.
     *
     * @param host 宿主实体
     * @return 部位 id 到状态快照的不可变有序 Map；未挂载时为空 Map
     */
    public static Map<ResourceLocation, PartSnapshot> getAllStates(LivingEntity host) {
        Objects.requireNonNull(host, "host");
        PartAttachment attachment = PartAttachments.get(host);
        return attachment == null ? Map.of() : attachment.snapshotAll();
    }

    /**
     * 返回宿主当前全部部位实体（按注册顺序逐个部位的碰撞箱展开）.
     *
     * @param host 宿主实体
     * @return 不可变列表；未挂载时为空列表
     */
    public static List<BodyPartEntity> getParts(LivingEntity host) {
        Objects.requireNonNull(host, "host");
        PartAttachment attachment = PartAttachments.get(host);
        return attachment == null ? List.of() : attachment.partList();
    }

    /**
     * 返回宿主的指定部位对应的全部碰撞箱实体.
     *
     * @param host   宿主实体
     * @param partId 部位 id
     * @return 不可变列表；该部位不存在时为空列表
     */
    public static List<BodyPartEntity> getParts(LivingEntity host, ResourceLocation partId) {
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(partId, "partId");
        PartAttachment attachment = PartAttachments.get(host);
        return attachment == null ? List.of() : attachment.partList(partId);
    }
}
