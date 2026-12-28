package top.matcha.somatics.api.shield;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

/**
 * 耐久护盾打碎事件（通知型, 不可取消, 仅服务端）.
 *
 * <p>护盾耐久归零并已从账本移除后触发；过量伤害不转嫁到本体.</p>
 */
public class ShieldBrokenEvent extends Event {

    private final UUID targetId;
    private final @Nullable LivingEntity target;
    private final DurabilityShieldSpec spec;
    private final double remainingBefore;
    private final DurabilityHitResult result;

    public ShieldBrokenEvent(LivingEntity target, DurabilityShieldSpec spec, double remainingBefore,
                             DurabilityHitResult result) {
        this(Objects.requireNonNull(target, "target").getUUID(), target, spec, remainingBefore, result);
    }

    public ShieldBrokenEvent(UUID targetId, @Nullable LivingEntity target, DurabilityShieldSpec spec,
                             double remainingBefore, DurabilityHitResult result) {
        this.targetId = Objects.requireNonNull(targetId, "targetId");
        this.target = target;
        this.spec = Objects.requireNonNull(spec, "spec");
        this.remainingBefore = remainingBefore;
        this.result = Objects.requireNonNull(result, "result");
        if (!result.broken()) {
            throw new IllegalArgumentException("ShieldBrokenEvent requires a broken DurabilityHitResult");
        }
    }

    public UUID getTargetId() {
        return targetId;
    }

    @Nullable
    public LivingEntity getTarget() {
        return target;
    }

    public DurabilityShieldSpec getSpec() {
        return spec;
    }

    public net.minecraft.resources.ResourceLocation getSourceId() {
        return spec.sourceId();
    }

    public double getRemainingBefore() {
        return remainingBefore;
    }

    public DurabilityHitResult getHitResult() {
        return result;
    }
}