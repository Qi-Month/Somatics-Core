package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * 数值计算前事件（DEDUPLICATE 之后, HITZONE 之前, 服务端, 可取消）.
 *
 * <p>可通过 {@link #setRawDamage} 改写通道原始伤害, 通过 {@link #addFlag}/{@link #removeFlag} 调整标志.
 * 去重登记在 DEDUPLICATE 已完成, 此处取消后该去重键仍保持占用.</p>
 */
@Cancelable
public class DamageCalculatingEvent extends Event {

    private final ResolutionContext context;

    public DamageCalculatingEvent(ResolutionContext context) {
        this.context = Objects.requireNonNull(context, "context");
    }

    public ResolutionContext getContext() {
        return context;
    }

    public DamagePacket getPacket() {
        return context.originalPacket();
    }

    public float getRawDamage(ResourceLocation channelId) {
        return context.channel(channelId).rawDamage();
    }

    /**
     * 改写通道原始伤害.
     *
     * @param channelId 通道 id
     * @param rawDamage 新的原始伤害, 有限且 >= 0
     */
    public void setRawDamage(ResourceLocation channelId, float rawDamage) {
        context.channel(channelId).setRawDamage(rawDamage);
    }

    public void addFlag(ResourceLocation channelId, DamageFlag flag) {
        context.channel(channelId).addFlag(flag);
    }

    public void removeFlag(ResourceLocation channelId, DamageFlag flag) {
        context.channel(channelId).removeFlag(flag);
    }

    /** 取消本次结算. */
    public void cancel(String reason) {
        context.cancel(reason);
        setCanceled(true);
    }
}