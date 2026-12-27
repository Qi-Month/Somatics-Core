package top.matcha.somatics.common.network;

import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import top.matcha.somatics.client.ClientPartSync;

/**
 * 服务端到客户端的部位完整状态快照包.
 */
public final class PartSyncPacket {

    private final int entityId;
    private final CompoundTag state;

    public PartSyncPacket(int entityId, CompoundTag state) {
        this.entityId = entityId;
        this.state = Objects.requireNonNull(state, "state");
    }

    public int entityId() {
        return entityId;
    }

    public CompoundTag state() {
        return state;
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeNbt(state);
    }

    public static PartSyncPacket decode(FriendlyByteBuf buffer) {
        int entityId = buffer.readVarInt();
        CompoundTag state = buffer.readNbt();
        return new PartSyncPacket(entityId, state == null ? new CompoundTag() : state);
    }

    public static void handle(PartSyncPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        int entityId = packet.entityId;
        CompoundTag state = packet.state.copy();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPartSync.receive(entityId, state)));
    }
}
