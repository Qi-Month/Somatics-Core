package top.matcha.somatics.api.shield;

import java.util.Objects;
import java.util.UUID;
import net.minecraftforge.eventbus.api.Event;

/**
 * 护盾时长到期事件（通知型, 不可取消, 仅服务端）.
 *
 * <p>在服务端 tick 末的到期清理中移除护盾后触发.</p>
 */
public class ShieldExpiredEvent extends Event {

    private final UUID targetId;
    private final ShieldSpec spec;

    public ShieldExpiredEvent(UUID targetId, ShieldSpec spec) {
        this.targetId = Objects.requireNonNull(targetId, "targetId");
        this.spec = Objects.requireNonNull(spec, "spec");
    }

    public UUID getTargetId() {
        return targetId;
    }

    public ShieldSpec getSpec() {
        return spec;
    }

    public net.minecraft.resources.ResourceLocation getSourceId() {
        return spec.sourceId();
    }
}