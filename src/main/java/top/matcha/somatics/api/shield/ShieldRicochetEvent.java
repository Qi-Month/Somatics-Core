package top.matcha.somatics.api.shield;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.damage.DamagePacket;

/**
 * 免伤屏障拦截投射物事件（通知型, 不可取消, 仅服务端）.
 *
 * <p>投射物命中被免伤屏障整击无效并给出 {@link ProjectileDisposition}（KILL 直接移除 / DROP 坠落）时触发.
 * 实际 kill/坠落由后续投射物执行层完成.</p>
 */
public class ShieldRicochetEvent extends Event {

    private final UUID targetId;
    private final @Nullable LivingEntity target;
    private final ImmunityShieldSpec spec;
    private final DamagePacket packet;
    private final ProjectileDisposition disposition;

    public ShieldRicochetEvent(LivingEntity target, ImmunityShieldSpec spec, DamagePacket packet,
                               ProjectileDisposition disposition) {
        this(Objects.requireNonNull(target, "target").getUUID(), target, spec, packet, disposition);
    }

    public ShieldRicochetEvent(UUID targetId, @Nullable LivingEntity target, ImmunityShieldSpec spec,
                               DamagePacket packet, ProjectileDisposition disposition) {
        this.targetId = Objects.requireNonNull(targetId, "targetId");
        this.target = target;
        this.spec = Objects.requireNonNull(spec, "spec");
        this.packet = Objects.requireNonNull(packet, "packet");
        this.disposition = Objects.requireNonNull(disposition, "disposition");
    }

    public UUID getTargetId() {
        return targetId;
    }

    @Nullable
    public LivingEntity getTarget() {
        return target;
    }

    public ImmunityShieldSpec getSpec() {
        return spec;
    }

    public net.minecraft.resources.ResourceLocation getSourceId() {
        return spec.sourceId();
    }

    public DamagePacket getPacket() {
        return packet;
    }

    public ProjectileDisposition getDisposition() {
        return disposition;
    }
}