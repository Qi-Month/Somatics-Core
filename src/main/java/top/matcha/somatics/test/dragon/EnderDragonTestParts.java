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

/**
 * 开发验证用末影龙 8 个逻辑部位的定义与注册.
 *
 * <p>测试内容, 后续随 test 包整体移除并迁移到应用层；本库正式内核不含具体怪物数值. 当前仅登记斩击肉质, 其他伤害类型保持默认肉质.</p>
 */
public final class EnderDragonTestParts {

    /** 测试部位 id 的路径前缀, 便于检索和整体清理. */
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
    private static final double NECK_HALF_SIZE = 1.0D;
    private static final double NECK_BACK_OFFSET = 3.0D;
    private static final double LEG_HALF_SIZE = 0.75D;
    private static final double LEG_LATERAL_OFFSET = 1.4D;
    private static final double LEG_BACK_OFFSET = -0.5D;
    private static final double LEG_MIN_Y_OFFSET = -1.5D;
    private static final double LEG_MAX_Y_OFFSET = 0.25D;

    private EnderDragonTestParts() {
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("somatics_core", PATH_PREFIX + name);
    }

    /**
     * 为原版末影龙注册测试部位；仅在模组构造阶段调用一次.
     */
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
                        1, subPartPositioner(0), Set.of()),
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

    private static Map<ResourceLocation, Integer> hitzone(int slashPercent) {
        return Map.of(DamageChannelRegistry.SLASH, slashPercent);
    }

    private static PartPositioner subPartPositioner(int subEntityIndex) {
        return (host, partialTick) -> {
            EnderDragon dragon = (EnderDragon) host;
            return new AABB[]{dragon.getSubEntities()[subEntityIndex].getBoundingBox()};
        };
    }

    /**
     * 脖子碰撞箱：原版 3x3 脖子 AABB 会完整包住 1x1 头部 AABB, 导致射线先命中脖子, 头部无法被选中.
     * 测试用脖子箱为 2x2x2（宽×高 2×2 的立方体）, 中心在头部中心沿飞行反方向退 3 格：两箱半边长之和 1.5,
     * 任意朝向下至少有一个轴的分离量 >= 3/sqrt(3) > 1.5, 头颈 AABB 不会重叠; 头部继续使用原版 AABB.
     */
    private static PartPositioner neckPositioner() {
        return (host, partialTick) -> {
            EnderDragon dragon = (EnderDragon) host;
            EnderDragonPart[] parts = dragon.getSubEntities();
            AABB headBox = parts[0].getBoundingBox();
            AABB neckBox = parts[1].getBoundingBox();
            Vec3 direction = new Vec3(headBox.getCenter().x - neckBox.getCenter().x,
                    headBox.minY - neckBox.minY, headBox.getCenter().z - neckBox.getCenter().z);
            if (direction.lengthSqr() < 1.0E-6D) {
                direction = new Vec3(0.0D, 0.0D, -1.0D);
            } else {
                direction = direction.normalize();
            }
            Vec3 center = headBox.getCenter().subtract(direction.scale(NECK_BACK_OFFSET));
            return new AABB[]{new AABB(center.x - NECK_HALF_SIZE, center.y - NECK_HALF_SIZE, center.z - NECK_HALF_SIZE,
                    center.x + NECK_HALF_SIZE, center.y + NECK_HALF_SIZE, center.z + NECK_HALF_SIZE)};
        };
    }

    private static PartPositioner tailPositioner() {
        return (host, partialTick) -> {
            EnderDragon dragon = (EnderDragon) host;
            EnderDragonPart[] parts = dragon.getSubEntities();
            return new AABB[]{parts[3].getBoundingBox(), parts[4].getBoundingBox(), parts[5].getBoundingBox()};
        };
    }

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

    /**
     * 把原版自带的 EnderDragonPart 映射为本库登记的同名逻辑部位的碰撞箱实体.
     *
     * @param dragon     末影龙宿主
     * @param vanillaPart 原版 subEntities 中的部件
     * @return 对应的本库碰撞箱；无法识别时返回 null
     */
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