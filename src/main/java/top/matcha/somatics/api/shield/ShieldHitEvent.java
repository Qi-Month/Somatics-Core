package top.matcha.somatics.api.shield;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

/**
 * 耐久护盾部位受击事件（通知型, 不可取消, 仅服务端）.
 *
 * <p>在护盾耐久被实际扣除后触发；命中只扣护盾耐久, 不扣本体血量, 不产生本体冲击或异常积蓄.
 * 耐久归零时随后触发 {@link ShieldBrokenEvent}.</p>
 */
public class ShieldHitEvent extends Event {

    private final UUID targetId;
    private final @Nullable LivingEntity target;
    private final DurabilityShieldSpec spec;
    private final double remainingBefore;
    private final DurabilityHitResult result;

    public ShieldHitEvent(LivingEntity target, DurabilityShieldSpec spec, double remainingBefore,
                          DurabilityHitResult result) {
        this(Objects.requireNonNull(target, "target").getUUID(), target, spec, remainingBefore, result);
    }

    public ShieldHitEvent(UUID targetId, @Nullable LivingEntity target, DurabilityShieldSpec spec,
                          double remainingBefore, DurabilityHitResult result) {
        this.targetId = Objects.requireNonNull(targetId, "targetId");
        this.target = target;
        this.spec = Objects.requireNonNull(spec, "spec");
        this.remainingBefore = remainingBefore;
        this.result = Objects.requireNonNull(result, "result");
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