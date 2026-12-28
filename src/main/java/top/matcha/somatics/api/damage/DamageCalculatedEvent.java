package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * 最终取整后、提交前事件（FINAL_DAMAGE 阶段内, 服务端, 可取消）.
 *
 * <p>此时各通道 finalDamage 已按 {@code x<=0 -> 0; 否则 max(1, floor(x+0.5))} 取整; 可改写最终整数或取消.
 * 取消后返回 outcome=CANCELLED 且不产生任何伤害副作用, 已登记的去重键保持占用.</p>
 */
@Cancelable
public class DamageCalculatedEvent extends Event {

    private final ResolutionContext context;

    public DamageCalculatedEvent(ResolutionContext context) {
        this.context = Objects.requireNonNull(context, "context");
    }

    public ResolutionContext getContext() {
        return context;
    }

    public DamagePacket getPacket() {
        return context.originalPacket();
    }

    public int getFinalDamage(ResourceLocation channelId) {
        return context.channel(channelId).finalDamage();
    }

    /**
     * 改写通道最终整数伤害.
     *
     * @param channelId   通道 id
     * @param finalDamage 新的最终整数, >= 0
     */
    public void setFinalDamage(ResourceLocation channelId, int finalDamage) {
        context.setFinalDamage(channelId, finalDamage);
    }

    public int getTotalFinalDamage() {
        return context.sumFinalDamage();
    }

    /** 取消本次结算. */
    public void cancel(String reason) {
        context.cancel(reason);
        setCanceled(true);
    }
}