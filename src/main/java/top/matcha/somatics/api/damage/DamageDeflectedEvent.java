package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraftforge.eventbus.api.Event;

/**
 * 弹刀结果通知事件（DEFLECTION 阶段, 服务端, 只读）.
 */
public class DamageDeflectedEvent extends Event {

    private final ResolutionContext context;

    public DamageDeflectedEvent(ResolutionContext context) {
        this.context = Objects.requireNonNull(context, "context");
    }

    public ResolutionContext getContext() {
        return context;
    }

    public DamagePacket getPacket() {
        return context.originalPacket();
    }
}