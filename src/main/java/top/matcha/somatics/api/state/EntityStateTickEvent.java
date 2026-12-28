package top.matcha.somatics.api.state;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;

/**
 * 实体状态 tick 事件（服务端, 每个活跃状态每个服务端 tick 触发一次, 不可取消）.
 *
 * <p>在服务端 tick 末、倒计时扣减之前发布；{@link #getRemainingTicks()} 是本次扣减前的剩余值.
 * 事件结束后本库才推进倒计时与到期. 监听者在事件中移除该状态时本轮不再重复处理；
 * 在事件中刷新该状态时本轮不再扣减; 本轮新增的状态从下一 tick 才开始接收本事件.</p>
 */
public class EntityStateTickEvent extends Event {

    private final LivingEntity entity;
    private final ResourceLocation stateId;
    private final int remainingTicks;

    public EntityStateTickEvent(LivingEntity entity, ResourceLocation stateId, int remainingTicks) {
        this.entity = Objects.requireNonNull(entity, "entity");
        this.stateId = Objects.requireNonNull(stateId, "stateId");
        if (remainingTicks < -1) {
            throw new IllegalArgumentException("Remaining ticks must be -1 or >= 0, got " + remainingTicks);
        }
        this.remainingTicks = remainingTicks;
    }

    /** 当前处于该状态的实体. */
    public LivingEntity getEntity() {
        return entity;
    }

    /** 当前活跃状态 id. */
    public ResourceLocation getStateId() {
        return stateId;
    }

    /** 本次扣减前的剩余时长（-1 永久或非负 tick 数）; 监听者可通过状态 API 实时查询最新值. */
    public int getRemainingTicks() {
        return remainingTicks;
    }
}