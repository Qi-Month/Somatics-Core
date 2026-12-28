package top.matcha.somatics.api.shield;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/**
 * 耐久护盾部位的位置回调：给出该护盾全部碰撞箱在给定 tick 渲染分数下的世界空间包围盒.
 *
 * <p>与部位位置回调类似：数组长度必须等于 {@link DurabilityShieldSpec#boxCount()}, 每个元素非空
 * 且坐标有限; 客户端与服务端各自以同一组参数调用, 服务端固定以 partialTick = 1 调用. 库不读取动画数据,
 * 跟随骨骼或动画的护盾由使用方在回调内自行计算, 且计算须能在两端复现.</p>
 */
@FunctionalInterface
public interface ShieldPositioner {

    /**
     * 解析护盾碰撞箱包围盒.
     *
     * @param host        宿主实体
     * @param partialTick 渲染分数, 服务端固定以 1 调用
     * @return 长度等于 {@link DurabilityShieldSpec#boxCount()} 的世界空间包围盒数组
     */
    AABB[] resolve(LivingEntity host, float partialTick);
}