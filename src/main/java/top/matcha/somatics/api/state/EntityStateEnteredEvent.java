package top.matcha.somatics.api.state;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * 实体状态进入事件（服务端, 可取消）.
 *
 * <p>在一个全新的状态写入账本之前发布. 取消后状态不加入、不参与 tick、不写入持久化, add 返回 false.
 * 监听者可通过 {@link #setDurationTicks(int)} 改写本次时长, 最终采用的时长参与计时与同步.
 * 对已存在状态的重复添加只刷新时长, 不发布本事件.</p>
 */
@Cancelable
public class EntityStateEnteredEvent extends Event {

    private final LivingEntity entity;
    private final ResourceLocation stateId;
    private int durationTicks;

    public EntityStateEnteredEvent(LivingEntity entity, ResourceLocation stateId, int durationTicks) {
        this.entity = Objects.requireNonNull(entity, "entity");
        this.stateId = Objects.requireNonNull(stateId, "stateId");
        this.durationTicks = EntityStateDefinition.validateDuration(durationTicks);
    }

    /** 即将进入状态的目标实体. */
    public LivingEntity getEntity() {
        return entity;
    }

    /** 即将进入的状态 id. */
    public ResourceLocation getStateId() {
        return stateId;
    }

    /** 当前本次进入将采用的时长（-1 永久或非负 tick 数）; 可能已被其他监听者改写. */
    public int getDurationTicks() {
        return durationTicks;
    }

    /**
     * 改写本次状态的初始时长并立即对后续监听者生效.
     *
     * @param durationTicks -1（永久）或非负整数
     * @throws IllegalArgumentException durationTicks 小于 -1
     */
    public void setDurationTicks(int durationTicks) {
        this.durationTicks = EntityStateDefinition.validateDuration(durationTicks);
    }
}