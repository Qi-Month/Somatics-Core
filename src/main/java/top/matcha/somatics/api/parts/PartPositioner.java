package top.matcha.somatics.api.parts;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/**
 * 部位位置回调：给出该部位全部碰撞箱在给定 tick 渲染分数下的世界空间包围盒.
 *
 * <p>位置回调按部位定义注册, 一个回调只负责自己所属的部位。运行期约定：每 tick 客户端与服务端
 * 各自以同一组参数调用一次, 本库把返回的数组写回该部位的各个碰撞箱；返回数组长度必须与
 * {@link BodyPartDefinition#boxCount()} 一致, 坐标为世界空间。失活部位不再调用。库不读取动画数据,
 * 跟随骨骼或动画的部位由使用方在回调内自行计算, 且计算须能在两端复现。</p>
 *
 * <p>签名说明：设计提案中的第三个参数 {@code BodyPartEntity} 属运行期类, 本轮仅实现注册层尚未创建；
 * 回调闭包已知自身所属部位, 因此本轮采用 {@code (host, partialTick)} 两参签名。后续实现运行期碰撞箱时
 * 如需要更多上下文, 再评审是否恢复提案签名。</p>
 */
@FunctionalInterface
public interface PartPositioner {

    /**
     * 解析部位碰撞箱包围盒.
     *
     * @param host         宿主实体
     * @param partialTick  渲染分数, 服务端固定以 1 调用
     * @return 长度等于 {@link BodyPartDefinition#boxCount()} 的世界空间包围盒数组
     */
    AABB[] resolve(LivingEntity host, float partialTick);
}
