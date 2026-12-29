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

public class PartQueryApi {

	private PartQueryApi() {
	}

	// 查询指定部位的运行期状态快照.
	public static Optional<PartSnapshot> getState(LivingEntity host, ResourceLocation partId) {
		Objects.requireNonNull(host, "host");
		Objects.requireNonNull(partId, "partId");
		PartAttachment attachment = PartAttachments.get(host);
		return attachment == null ? Optional.empty() : attachment.snapshot(partId);
	}

	// 查询宿主全部部位的运行期状态快照, 按注册顺序排列.
	public static Map<ResourceLocation, PartSnapshot> getAllStates(LivingEntity host) {
		Objects.requireNonNull(host, "host");
		PartAttachment attachment = PartAttachments.get(host);
		return attachment == null ? Map.of() : attachment.snapshotAll();
	}

	// 返回宿主当前全部部位实体（按注册顺序逐个部位的碰撞箱展开）.
	public static List<BodyPartEntity> getParts(LivingEntity host) {
		Objects.requireNonNull(host, "host");
		PartAttachment attachment = PartAttachments.get(host);
		return attachment == null ? List.of() : attachment.partList();
	}

	// 返回宿主的指定部位对应的全部碰撞箱实体.
	public static List<BodyPartEntity> getParts(LivingEntity host, ResourceLocation partId) {
		Objects.requireNonNull(host, "host");
		Objects.requireNonNull(partId, "partId");
		PartAttachment attachment = PartAttachments.get(host);
		return attachment == null ? List.of() : attachment.partList(partId);
	}
}