package top.matcha.somatics.api.parts;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.common.parts.PartAttachment;
import top.matcha.somatics.common.parts.PartAttachments;

public class PartStateApi {

	private PartStateApi() {
	}

	// 启用或隐藏部位；隐藏后全部碰撞箱立即失活且不再刷新位置, 重新启用时按当前位置回调重…
	public static void setEnabled(LivingEntity entity, ResourceLocation partId, boolean enabled) {
		PartAttachment attachment = attachmentOf(entity, partId);
		if (attachment == null) {
			return;
		}
		attachment.setPartEnabled(partId, enabled);
	}

	// 开关部位是否可被命中；关闭后碰撞箱不参与命中, 启用与阶段状态保持不变.
	public static void setPickable(LivingEntity entity, ResourceLocation partId, boolean pickable) {
		PartAttachment attachment = attachmentOf(entity, partId);
		if (attachment == null) {
			return;
		}
		attachment.setPartPickable(partId, pickable);
	}

	// 开关部位可破坏性；关闭后命中只扣宿主总血, 不扣阶段耐久、不触发部位破坏事件.
	public static void setBreakable(LivingEntity entity, ResourceLocation partId, boolean breakable) {
		PartAttachment attachment = attachmentOf(entity, partId);
		if (attachment == null) {
			return;
		}
		attachment.setPartBreakable(partId, breakable);
	}

	// 手动推进一个阶段；不触发 PartBreakEvent/PartBrokenEven…
	public static void advanceStage(LivingEntity entity, ResourceLocation partId) {
		PartAttachment attachment = attachmentOf(entity, partId);
		if (attachment == null) {
			return;
		}
		attachment.advancePartStage(partId);
	}

	// 手动把部位回退到初始阶段并回满耐久；保留 enabled / pickable / …
	public static void resetStage(LivingEntity entity, ResourceLocation partId) {
		PartAttachment attachment = attachmentOf(entity, partId);
		if (attachment == null) {
			return;
		}
		attachment.resetPartStage(partId);
	}

	// 修复当前阶段耐久；amount 须有限且非负, 结果夹到当前阶段满值；不可破坏或已完…
	public static void repairDurability(LivingEntity entity, ResourceLocation partId, float amount) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(partId, "partId");
		if (!Float.isFinite(amount) || amount < 0.0F) {
			throw new IllegalArgumentException("Repair amount must be finite and >= 0, got " + amount);
		}
		if (entity.level().isClientSide) {
			return;
		}
		PartAttachment attachment = PartAttachments.get(entity);
		if (attachment == null) {
			return;
		}
		attachment.repairPartDurability(partId, amount);
	}

	// 把部位完整恢复到初始状态；三项开关恢复为 true, 解除 broken/sever…
	public static void restore(LivingEntity entity, ResourceLocation partId) {
		PartAttachment attachment = attachmentOf(entity, partId);
		if (attachment == null) {
			return;
		}
		attachment.restorePart(partId);
	}

	private static PartAttachment attachmentOf(LivingEntity entity, ResourceLocation partId) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(partId, "partId");
		if (entity.level().isClientSide) {
			return null;
		}
		return PartAttachments.get(entity);
	}
}