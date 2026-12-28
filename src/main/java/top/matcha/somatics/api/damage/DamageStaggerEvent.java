package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

/**
 * 硬直施加通知事件（STAGGER 阶段, 服务端）.
 */
public class DamageStaggerEvent extends Event {

    private final ResolutionContext context;

    public DamageStaggerEvent(ResolutionContext context) {
        this.context = Objects.requireNonNull(context, "context");
    }

    public ResolutionContext getContext() {
        return context;
    }

    public DamagePacket getPacket() {
        return context.originalPacket();
    }

    @Nullable
    public ImpactLevel getStaggerLevel() {
        return context.staggerLevel();
    }
}