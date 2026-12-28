package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;

/**
 * 部位破坏报酬事件（第 4 步为事件骨架, PART_BREAK 后处理接入后发布）.
 */
public class PartBreakRewardEvent extends Event {

    private final ResolutionContext context;
    private final ResourceLocation partId;

    public PartBreakRewardEvent(ResolutionContext context, ResourceLocation partId) {
        this.context = Objects.requireNonNull(context, "context");
        this.partId = Objects.requireNonNull(partId, "partId");
    }

    public ResolutionContext getContext() {
        return context;
    }

    public ResourceLocation getPartId() {
        return partId;
    }
}