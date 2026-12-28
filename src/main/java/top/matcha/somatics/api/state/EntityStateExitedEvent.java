package top.matcha.somatics.api.state;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;

/**
 * 实体状态退出事件（服务端, 不可取消）.
 *
 * <p>在状态已从账本移除之后发布, 监听者查询 {@link EntityStateApi#has} 应得到 false.
 * 仅在时长到期或通过公开 API 移除时触发; 死亡、销毁、离开世界、停服、读档过滤等内部清理静默执行.</p>
 */
public class EntityStateExitedEvent extends Event {

    private final LivingEntity entity;
    private final ResourceLocation stateId;
    private final StateExitReason reason;

    public EntityStateExitedEvent(LivingEntity entity, ResourceLocation stateId, StateExitReason reason) {
        this.entity = Objects.requireNonNull(entity, "entity");
        this.stateId = Objects.requireNonNull(stateId, "stateId");
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    /** 刚刚退出状态的目标实体. */
    public LivingEntity getEntity() {
        return entity;
    }

    /** 刚刚退出的状态 id. */
    public ResourceLocation getStateId() {
        return stateId;
    }

    /** 本次退出的原因. */
    public StateExitReason getReason() {
        return reason;
    }
}