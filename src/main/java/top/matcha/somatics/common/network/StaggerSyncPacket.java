package top.matcha.somatics.common.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import top.matcha.somatics.api.damage.ImpactLevel;
import top.matcha.somatics.api.stagger.StaggerState;
import top.matcha.somatics.client.ClientStaggerSync;

/**
 * 服务端到客户端的活跃硬直完整快照包（有序, 覆盖客户端缓存）.
 */
public final class StaggerSyncPacket {

    /** 单包允许的最大硬直条目数量. */
    public static final int MAX_STATES = 256;

    private final int entityId;
    private final List<StaggerState> states;

    public StaggerSyncPacket(int entityId, List<StaggerState> states) {
        this.entityId = entityId;
        Objects.requireNonNull(states, "states");
        if (states.size() > MAX_STATES) {
            throw new IllegalArgumentException("Too many stagger states in one snapshot: " + states.size());
        }
        List<StaggerState> copy = new ArrayList<>(states.size());
        for (StaggerState state : states) {
            copy.add(Objects.requireNonNull(state, "state"));
        }
        this.states = List.copyOf(copy);
    }

    public int entityId() {
        return entityId;
    }

    /** 不可变有序硬直快照（最高优先级在前）.
     */
    public List<StaggerState> states() {
        return states;
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeVarInt(states.size());
        for (StaggerState state : states) {
            buffer.writeResourceLocation(state.typeId());
            buffer.writeVarInt(state.typePriority());
            buffer.writeVarInt(state.level().ordinal());
            buffer.writeVarInt(state.totalTicks());
            buffer.writeVarInt(state.remainingTicks());
            buffer.writeDouble(state.knockback().x);
            buffer.writeDouble(state.knockback().y);
            buffer.writeDouble(state.knockback().z);
            buffer.writeResourceLocation(state.sourceId());
        }
    }

    public static StaggerSyncPacket decode(FriendlyByteBuf buffer) {
        int entityId = buffer.readVarInt();
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_STATES) {
            throw new IllegalArgumentException("Invalid stagger snapshot size: " + size);
        }
        List<StaggerState> states = new ArrayList<>(size);
        ImpactLevel[] levels = ImpactLevel.values();
        for (int index = 0; index < size; index++) {
            ResourceLocation typeId = buffer.readResourceLocation();
            int typePriority = buffer.readVarInt();
            int levelOrdinal = buffer.readVarInt();
            if (levelOrdinal < 0 || levelOrdinal >= levels.length) {
                throw new IllegalArgumentException("Invalid impact level ordinal in stagger snapshot: " + levelOrdinal);
            }
            int totalTicks = buffer.readVarInt();
            int remainingTicks = buffer.readVarInt();
            double x = buffer.readDouble();
            double y = buffer.readDouble();
            double z = buffer.readDouble();
            ResourceLocation sourceId = buffer.readResourceLocation();
            states.add(new StaggerState(typeId, typePriority, levels[levelOrdinal], totalTicks, remainingTicks,
                    new Vec3(x, y, z), sourceId));
        }
        return new StaggerSyncPacket(entityId, states);
    }

    public static void handle(StaggerSyncPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        int entityId = packet.entityId;
        List<StaggerState> states = packet.states;
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientStaggerSync.receive(entityId, states)));
    }
}