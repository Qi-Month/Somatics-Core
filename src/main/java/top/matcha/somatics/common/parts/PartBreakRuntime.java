package top.matcha.somatics.common.parts;

import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.damage.PartBreakRewardEvent;
import top.matcha.somatics.api.damage.ResolutionContext;
import top.matcha.somatics.api.parts.BodyPartDefinition;
import top.matcha.somatics.api.parts.BodyPartRegistry;
import top.matcha.somatics.api.parts.BreakBehavior;
import top.matcha.somatics.api.parts.BreakStage;
import top.matcha.somatics.api.parts.PartBreakReward;
import top.matcha.somatics.api.parts.PartBreakRewardRegistry;
import top.matcha.somatics.api.parts.TemporaryEntityApi;
import top.matcha.somatics.common.damage.DamageHealthApplier;

public class PartBreakRuntime {
	// 禁止实例化破坏后处理运行期.
	private PartBreakRuntime() {
	}

	// 在 PART_BREAK 阶段处理破坏奖励、残肢与待生成遗体.
	public static void process(ResolutionContext context) {
		Objects.requireNonNull(context, "context");
		if (context.isPreview() || context.target() == null || context.level() == null) {
			return;
		}
		LivingEntity target = context.target();
		ServerLevel level = context.level();
		ResourceLocation partId = context.partId();
		if (partId == null) {
			return;
		}
		int stageBefore = context.request().partStageBefore();
		boolean fullyBrokenNow = context.broken() && !context.request().partBrokenBefore();
		boolean severedNow = context.severed() && !context.request().partSeveredBefore();
		boolean stageAdvanced = context.stageAfter() > stageBefore;
		if (!stageAdvanced && !fullyBrokenNow && !severedNow) {
			return;
		}
		BodyPartDefinition definition = BodyPartRegistry.get(target.getType(), partId).orElse(null);
		BreakStage stage = null;
		if (definition != null && stageBefore >= 0 && stageBefore < definition.stages().size()) {
			stage = definition.stages().get(stageBefore);
		}
		Vec3 anchor = partAnchor(context, target);
		DamageSource source = DamageHealthApplier.eventSource(level, context.originalPacket());
		List<PartBreakReward> rewards = PartBreakRewardRegistry.get(target.getType(), partId, stageBefore);
		List<ItemStack> generated = RewardDropRuntime.grantAll(level, anchor, target, source, rewards);
		int limbEntityId = -1;
		if (stage != null && stage.behavior() == BreakBehavior.SEVER && stage.severedEntity() != null) {
			limbEntityId = spawnLimb(level, target, stage.severedEntity(), anchor);
		}
		MinecraftForge.EVENT_BUS.post(new PartBreakRewardEvent(context, partId, stageBefore,
				stage == null ? null : stage.behavior(), context.broken(), context.severed(), generated, limbEntityId));
		CorpseRuntime.flushDeferred(target);
	}

	// 计算逻辑部位主碰撞箱的世界位置，失败时退回宿主中心.
	private static Vec3 partAnchor(ResolutionContext context, LivingEntity target) {
		if (context.hitPart() != null) {
			return context.hitPart().getBoundingBox().getCenter();
		}
		return target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
	}

	// 按约定生成残肢实体，失败时仅记录日志.
	private static int spawnLimb(ServerLevel level, LivingEntity target, EntityType<?> entityType, Vec3 anchor) {
		try {
			Entity limb = entityType.create(level);
			if (limb == null) {
				SomaticsCore.LOGGER.warn("Severed entity type {} could not be created", entityType);
				return -1;
			}
			limb.moveTo(anchor.x, anchor.y, anchor.z, target.getYRot(), target.getXRot());
			limb.setDeltaMovement(target.getDeltaMovement());
			level.addFreshEntity(limb);
			TemporaryEntityApi.scheduleDespawn(limb, TemporaryEntityApi.DEFAULT_LIFETIME_TICKS);
			return limb.getId();
		} catch (RuntimeException exception) {
			SomaticsCore.LOGGER.warn("Failed to spawn severed entity {}", entityType, exception);
			return -1;
		}
	}
}