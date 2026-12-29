package top.matcha.somatics.test.dragon;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import top.matcha.somatics.api.damage.DamageChannelRegistry;
import top.matcha.somatics.api.parts.BodyPartDefinition;
import top.matcha.somatics.api.parts.BodyPartRegistry;
import top.matcha.somatics.api.parts.BreakBehavior;
import top.matcha.somatics.api.parts.BreakStage;
import top.matcha.somatics.api.parts.PartPositioner;
import top.matcha.somatics.common.parts.BodyPartEntity;
import top.matcha.somatics.common.parts.PartAttachment;
import top.matcha.somatics.common.parts.PartAttachments;

public class EnderDragonTestParts {
	public static final String PATH_PREFIX = "test/ender_dragon/";
	public static final ResourceLocation HEAD = id("head");
	public static final ResourceLocation NECK = id("neck");
	public static final ResourceLocation BODY = id("body");
	public static final ResourceLocation LEG_LEFT = id("leg_left");
	public static final ResourceLocation LEG_RIGHT = id("leg_right");
	public static final ResourceLocation WING_LEFT = id("wing_left");
	public static final ResourceLocation WING_RIGHT = id("wing_right");
	public static final ResourceLocation TAIL = id("tail");
	public static final float HEAD_DURABILITY = 35.0F;
	public static final float BODY_DURABILITY = 50.0F;
	public static final float WING_DURABILITY = 30.0F;
	private static final double HEAD_HALF_SIZE = 0.75D;
	private static final double HEAD_UP_OFFSET = 0.5D;
	private static final double NECK_HALF_SIZE = 1.0D;
	private static final double NECK_BACK_OFFSET = 3.0D;
	private static final double NECK_RAISE_OFFSET = 1.0D;
	private static final double NECK_SEPARATION_MARGIN = 0.01D;
	private static final double LEG_HALF_SIZE = 0.75D;
	private static final double LEG_LATERAL_OFFSET = 1.4D;
	private static final double LEG_BACK_OFFSET = -0.5D;
	private static final double LEG_MIN_Y_OFFSET = -1.5D;
	private static final double LEG_MAX_Y_OFFSET = 0.25D;

	// 禁止实例化末影龙测试部位定义
	private EnderDragonTestParts() {
	}

	// 生成末影龙测试部位 id
	private static ResourceLocation id(String name) {
		return ResourceLocation.fromNamespaceAndPath("somatics_core", PATH_PREFIX + name);
	}

	// 注册末影龙八部位测试定义
	public static void register() {
		int slashHead = 75;
		int slashBody = 55;
		int slashNeck = 30;
		int slashLeg = 25;
		int slashWing = 35;
		int slashTail = 20;
		BodyPartRegistry.register(EntityType.ENDER_DRAGON,
				new BodyPartDefinition(HEAD, hitzone(slashHead),
						List.of(new BreakStage(HEAD_DURABILITY, BreakBehavior.BREAK),
								new BreakStage(HEAD_DURABILITY, BreakBehavior.BREAK)),
						1, headPositioner(), Set.of()),
				new BodyPartDefinition(NECK, hitzone(slashNeck), List.of(),
						1, neckPositioner(), Set.of()),
				new BodyPartDefinition(BODY, hitzone(slashBody),
						List.of(new BreakStage(BODY_DURABILITY, BreakBehavior.BREAK)),
						1, subPartPositioner(2), Set.of()),
				new BodyPartDefinition(LEG_LEFT, hitzone(slashLeg), List.of(),
						1, legPositioner(-1), Set.of()),
				new BodyPartDefinition(LEG_RIGHT, hitzone(slashLeg), List.of(),
						1, legPositioner(1), Set.of()),
				new BodyPartDefinition(WING_LEFT, hitzone(slashWing),
						List.of(new BreakStage(WING_DURABILITY, BreakBehavior.BREAK)),
						1, subPartPositioner(7), Set.of()),
				new BodyPartDefinition(WING_RIGHT, hitzone(slashWing),
						List.of(new BreakStage(WING_DURABILITY, BreakBehavior.BREAK)),
						1, subPartPositioner(6), Set.of()),
				new BodyPartDefinition(TAIL, hitzone(slashTail), List.of(),
						3, tailPositioner(), Set.of()));
	}

	// 构造单一斩击肉质表
	private static Map<ResourceLocation, Integer> hitzone(int slashPercent) {
		return Map.of(DamageChannelRegistry.SLASH, slashPercent);
	}

	// 复用原版部件的当前包围盒
	private static PartPositioner subPartPositioner(int subEntityIndex) {
		return (host, partialTick) -> {
			EnderDragon dragon = (EnderDragon) host;
			return new AABB[]{dragon.getSubEntities()[subEntityIndex].getBoundingBox()};
		};
	}

	// 构造放大并上移的头部碰撞箱
	private static PartPositioner headPositioner() {
		return (host, partialTick) -> {
			EnderDragon dragon = (EnderDragon) host;
			Vec3 center = dragon.getSubEntities()[0].getBoundingBox().getCenter()
					.add(0.0D, HEAD_UP_OFFSET, 0.0D);
			return new AABB[]{boxAtCenter(center, HEAD_HALF_SIZE)};
		};
	}

	// 构造抬高后避开头部的脖子箱
	private static PartPositioner neckPositioner() {
		return (host, partialTick) -> {
			EnderDragon dragon = (EnderDragon) host;
			EnderDragonPart[] parts = dragon.getSubEntities();
			AABB vanillaHeadBox = parts[0].getBoundingBox();
			AABB vanillaNeckBox = parts[1].getBoundingBox();
			Vec3 direction = new Vec3(vanillaHeadBox.getCenter().x - vanillaNeckBox.getCenter().x,
					vanillaHeadBox.minY - vanillaNeckBox.minY,
					vanillaHeadBox.getCenter().z - vanillaNeckBox.getCenter().z);
			if (direction.lengthSqr() < 1.0E-6D) {
				direction = new Vec3(0.0D, 0.0D, -1.0D);
			} else {
				direction = direction.normalize();
			}
			Vec3 neckCenter = vanillaHeadBox.getCenter().subtract(direction.scale(NECK_BACK_OFFSET))
					.add(0.0D, NECK_RAISE_OFFSET, 0.0D);
			AABB headCollisionBox = boxAtCenter(vanillaHeadBox.getCenter().add(0.0D, HEAD_UP_OFFSET, 0.0D),
					HEAD_HALF_SIZE);
			AABB neckBox = boxAtCenter(neckCenter, NECK_HALF_SIZE);
			neckCenter = separateNeckFromHead(neckCenter, headCollisionBox, neckBox);
			return new AABB[]{boxAtCenter(neckCenter, NECK_HALF_SIZE)};
		};
	}

	// 按中心与半边长构造立方体
	private static AABB boxAtCenter(Vec3 center, double halfSize) {
		return new AABB(center.x - halfSize, center.y - halfSize, center.z - halfSize,
				center.x + halfSize, center.y + halfSize, center.z + halfSize);
	}

	// 沿较近水平轴移开重合的脖子箱
	private static Vec3 separateNeckFromHead(Vec3 center, AABB headBox, AABB neckBox) {
		if (!headBox.intersects(neckBox)) {
			return center;
		}
		double requiredGap = HEAD_HALF_SIZE + NECK_HALF_SIZE + NECK_SEPARATION_MARGIN;
		double gapX = requiredGap - Math.abs(neckBox.getCenter().x - headBox.getCenter().x);
		double gapZ = requiredGap - Math.abs(neckBox.getCenter().z - headBox.getCenter().z);
		if (gapX <= gapZ) {
			double signX = neckBox.getCenter().x >= headBox.getCenter().x ? 1.0D : -1.0D;
			return center.add(signX * gapX, 0.0D, 0.0D);
		}
		double signZ = neckBox.getCenter().z >= headBox.getCenter().z ? 1.0D : -1.0D;
		return center.add(0.0D, 0.0D, signZ * gapZ);
	}

	// 复用原版三段尾巴碰撞箱
	private static PartPositioner tailPositioner() {
		return (host, partialTick) -> {
			EnderDragon dragon = (EnderDragon) host;
			EnderDragonPart[] parts = dragon.getSubEntities();
			return new AABB[]{parts[3].getBoundingBox(), parts[4].getBoundingBox(), parts[5].getBoundingBox()};
		};
	}

	// 按航向构建左右腿近似箱
	private static PartPositioner legPositioner(int side) {
		return (host, partialTick) -> {
			EnderDragon dragon = (EnderDragon) host;
			double yaw = Math.toRadians(dragon.getYRot());
			double forwardX = Math.sin(yaw);
			double forwardZ = -Math.cos(yaw);
			double rightX = -forwardZ;
			double rightZ = forwardX;
			double centerX = dragon.getX() + forwardX * LEG_BACK_OFFSET + rightX * LEG_LATERAL_OFFSET * side;
			double centerZ = dragon.getZ() + forwardZ * LEG_BACK_OFFSET + rightZ * LEG_LATERAL_OFFSET * side;
			double minY = dragon.getY() + LEG_MIN_Y_OFFSET;
			double maxY = dragon.getY() + LEG_MAX_Y_OFFSET;
			return new AABB[]{new AABB(centerX - LEG_HALF_SIZE, minY, centerZ - LEG_HALF_SIZE,
					centerX + LEG_HALF_SIZE, maxY, centerZ + LEG_HALF_SIZE)};
		};
	}

	// 查找原版部件对应的本库碰撞箱
	public static BodyPartEntity bodyPartFor(EnderDragon dragon, EnderDragonPart vanillaPart) {
		EnderDragonPart[] parts = dragon.getSubEntities();
		if (vanillaPart == parts[0]) {
			return box(dragon, HEAD, 0);
		}
		if (vanillaPart == parts[1]) {
			return box(dragon, NECK, 0);
		}
		if (vanillaPart == parts[2]) {
			return box(dragon, BODY, 0);
		}
		if (vanillaPart == parts[3]) {
			return box(dragon, TAIL, 0);
		}
		if (vanillaPart == parts[4]) {
			return box(dragon, TAIL, 1);
		}
		if (vanillaPart == parts[5]) {
			return box(dragon, TAIL, 2);
		}
		if (vanillaPart == parts[6]) {
			return box(dragon, WING_RIGHT, 0);
		}
		if (vanillaPart == parts[7]) {
			return box(dragon, WING_LEFT, 0);
		}
		return null;
	}

	// 按部位 id 和箱下标取碰撞箱
	private static BodyPartEntity box(LivingEntity host, ResourceLocation partId, int boxIndex) {
		PartAttachment attachment = PartAttachments.getOrCreate(host);
		if (attachment == null) {
			return null;
		}
		List<BodyPartEntity> boxes = attachment.partList(partId);
		if (boxIndex < 0 || boxIndex >= boxes.size()) {
			return null;
		}
		return boxes.get(boxIndex);
	}
}