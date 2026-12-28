package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;

/**
 * 积蓄阈值触发事件（第 4 步为事件骨架, 接入计数器子系统后发布）.
 */
public class AccumulationThresholdEvent extends Event {

    private final ResolutionContext context;
    private final ResourceLocation counterId;
    private final float value;

    public AccumulationThresholdEvent(ResolutionContext context, ResourceLocation counterId, float value) {
        this.context = Objects.requireNonNull(context, "context");
        this.counterId = Objects.requireNonNull(counterId, "counterId");
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException("Threshold value must be finite, got " + value);
        }
        this.value = value;
    }

    public ResolutionContext getContext() {
        return context;
    }

    public ResourceLocation getCounterId() {
        return counterId;
    }

    public float getValue() {
        return value;
    }
}