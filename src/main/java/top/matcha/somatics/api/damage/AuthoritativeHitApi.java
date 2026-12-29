package top.matcha.somatics.api.damage;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.parts.PartQueryApi;
import top.matcha.somatics.api.shield.DamageShieldApi;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ShieldState;
import top.matcha.somatics.common.network.AuthoritativeHitFeedbackPacket;
import top.matcha.somatics.common.network.SomaticsNetwork;
import top.matcha.somatics.common.parts.BodyPartEntity;

public class AuthoritativeHitApi {

	private static final float SERVER_PARTIAL_TICK = 1.0F;

	private AuthoritativeHitApi() {
	}

	// 按服务端当前姿态结算线段命中的权威结果.
	public static AuthoritativeHitResult resolveSegment(ServerLevel level, DamagePacket packet, LivingEntity target,
			Vec3 start, Vec3 end) {
		return resolveSegment(level, null, 0, packet, target, start, end);
	}

	// 按服务端当前姿态结算线段命中并反馈给请求玩家.
	public static AuthoritativeHitResult resolveSegment(ServerLevel level, @Nullable ServerPlayer requester,
			int requestId, DamagePacket packet, LivingEntity target, Vec3 start, Vec3 end) {
		requireServerArguments(level, packet, target);
		requireFinite(start, "start");
		requireFinite(end, "end");
		AuthoritativeHitResult result = resolveSegmentServer(level, packet, target, start, end);
		sendFeedback(requester, requestId, target, result);
		return result;
	}

	// 按服务端当前位置就近选择碰撞箱并结算范围命中的权威结果.
	public static AuthoritativeHitResult resolveNearest(ServerLevel level, DamagePacket packet, LivingEntity target,
			Vec3 origin) {
		return resolveNearest(level, null, 0, packet, target, origin);
	}

	// 按服务端当前位置就近结算范围命中并反馈给请求玩家.
	public static AuthoritativeHitResult resolveNearest(ServerLevel level, @Nullable ServerPlayer requester,
			int requestId, DamagePacket packet, LivingEntity target, Vec3 origin) {
		requireServerArguments(level, packet, target);
		requireFinite(origin, "origin");
		AuthoritativeHitResult result = resolveNearestServer(level, packet, target, origin);
		sendFeedback(requester, requestId, target, result);
		return result;
	}

	// 在服务端执行线段命中检测并进入统一伤害管线.
	private static AuthoritativeHitResult resolveSegmentServer(ServerLevel level, DamagePacket packet,
			LivingEntity target, Vec3 start, Vec3 end) {
		if (target.isRemoved() || !target.isAlive()) {
			return AuthoritativeHitResult.miss(target.getId());
		}
		Optional<ShieldState> shield = DamageShieldApi.getShield(target);
		if (shield.isPresent() && shield.get() instanceof DurabilityShieldState durability) {
			List<AABB> boxes = DamageShieldApi.getHitboxes(target, SERVER_PARTIAL_TICK);
			int boxIndex = earliestBoxHit(boxes, start, end);
			if (boxIndex >= 0) {
				ResourceLocation sourceId = durability.spec().sourceId();
				HitReceipt receipt = DamageResolver.resolveShieldHit(level, packet, target, sourceId, boxIndex);
				return new AuthoritativeHitResult(true, target.getId(), null, boxIndex, true, sourceId, receipt);
			}
		}
		BodyPartEntity bestPart = null;
		double bestDistance = Double.MAX_VALUE;
		for (BodyPartEntity part : PartQueryApi.getParts(target)) {
			if (!part.isPickable()) {
				continue;
			}
			double distance = segmentDistance(part.getBoundingBox(), start, end);
			if (distance < bestDistance) {
				bestDistance = distance;
				bestPart = part;
			}
		}
		if (bestPart != null) {
			HitReceipt receipt = DamageResolver.resolve(level, packet, target, bestPart, bestPart.getBoxIndex());
			return new AuthoritativeHitResult(true, target.getId(), bestPart.getPartId(), bestPart.getBoxIndex(),
					false, null, receipt);
		}
		if (segmentDistance(target.getBoundingBox(), start, end) < Double.MAX_VALUE) {
			HitReceipt receipt = DamageResolver.resolve(level, packet, target, null, -1);
			return new AuthoritativeHitResult(true, target.getId(), null, -1, false, null, receipt);
		}
		return AuthoritativeHitResult.miss(target.getId());
	}

	// 在服务端执行最近碰撞箱选择并进入统一伤害管线.
	private static AuthoritativeHitResult resolveNearestServer(ServerLevel level, DamagePacket packet,
			LivingEntity target, Vec3 origin) {
		if (target.isRemoved() || !target.isAlive()) {
			return AuthoritativeHitResult.miss(target.getId());
		}
		Optional<ShieldState> shield = DamageShieldApi.getShield(target);
		if (shield.isPresent() && shield.get() instanceof DurabilityShieldState durability) {
			List<AABB> boxes = DamageShieldApi.getHitboxes(target, SERVER_PARTIAL_TICK);
			int boxIndex = nearestBox(boxes, origin);
			if (boxIndex >= 0) {
				ResourceLocation sourceId = durability.spec().sourceId();
				HitReceipt receipt = DamageResolver.resolveShieldHit(level, packet, target, sourceId, boxIndex);
				return new AuthoritativeHitResult(true, target.getId(), null, boxIndex, true, sourceId, receipt);
			}
		}
		BodyPartEntity bestPart = null;
		double bestDistance = Double.MAX_VALUE;
		for (BodyPartEntity part : PartQueryApi.getParts(target)) {
			if (!part.isPickable()) {
				continue;
			}
			double distance = part.getBoundingBox().distanceToSqr(origin);
			if (distance < bestDistance) {
				bestDistance = distance;
				bestPart = part;
			}
		}
		if (bestPart != null) {
			HitReceipt receipt = DamageResolver.resolve(level, packet, target, bestPart, bestPart.getBoxIndex());
			return new AuthoritativeHitResult(true, target.getId(), bestPart.getPartId(), bestPart.getBoxIndex(),
					false, null, receipt);
		}
		HitReceipt receipt = DamageResolver.resolve(level, packet, target, null, -1);
		return new AuthoritativeHitResult(true, target.getId(), null, -1, false, null, receipt);
	}

	// 返回线段最先命中的护盾碰撞箱下标，未命中返回 -1.
	private static int earliestBoxHit(List<AABB> boxes, Vec3 start, Vec3 end) {
		int bestIndex = -1;
		double bestDistance = Double.MAX_VALUE;
		for (int index = 0; index < boxes.size(); index++) {
			double distance = segmentDistance(boxes.get(index), start, end);
			if (distance < bestDistance) {
				bestDistance = distance;
				bestIndex = index;
			}
		}
		return bestIndex;
	}

	// 返回离来源点最近的护盾碰撞箱下标，空列表返回 -1.
	private static int nearestBox(List<AABB> boxes, Vec3 origin) {
		int bestIndex = -1;
		double bestDistance = Double.MAX_VALUE;
		for (int index = 0; index < boxes.size(); index++) {
			double distance = boxes.get(index).distanceToSqr(origin);
			if (distance < bestDistance) {
				bestDistance = distance;
				bestIndex = index;
			}
		}
		return bestIndex;
	}

	// 计算线段命中包围盒的最小起始距离，未命中返回最大值.
	private static double segmentDistance(AABB box, Vec3 start, Vec3 end) {
		if (box.contains(start)) {
			return 0.0D;
		}
		Optional<Vec3> hit = box.clip(start, end);
		if (hit.isEmpty()) {
			return Double.MAX_VALUE;
		}
		return start.distanceToSqr(hit.get());
	}

	// 向发起攻击的玩家回传权威命中反馈.
	private static void sendFeedback(@Nullable ServerPlayer requester, int requestId, LivingEntity target,
			AuthoritativeHitResult result) {
		if (requester == null) {
			return;
		}
		SomaticsNetwork.sendAuthoritativeHitFeedback(requester,
				AuthoritativeHitFeedbackPacket.fromResult(requestId, target.getId(), result));
	}

	// 校验服务端命中结算的基础参数.
	private static void requireServerArguments(ServerLevel level, DamagePacket packet, LivingEntity target) {
		Objects.requireNonNull(level, "level");
		Objects.requireNonNull(packet, "packet");
		Objects.requireNonNull(target, "target");
		if (target.level() != level) {
			throw new IllegalArgumentException("Target must belong to the provided server level");
		}
	}

	// 校验向量坐标均为有限数.
	private static void requireFinite(Vec3 vector, String name) {
		Objects.requireNonNull(vector, name);
		if (!Double.isFinite(vector.x) || !Double.isFinite(vector.y) || !Double.isFinite(vector.z)) {
			throw new IllegalArgumentException(name + " must contain finite coordinates");
		}
	}
}