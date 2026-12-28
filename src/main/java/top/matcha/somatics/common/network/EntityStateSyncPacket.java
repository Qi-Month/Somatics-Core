package top.matcha.somatics.common.network;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import top.matcha.somatics.client.ClientEntityStateSync;

/**
 * 服务端到客户端的实体活跃状态完整快照包（服务端权威, 每次覆盖客户端本地状态与剩余时长）.
 */
public final class EntityStateSyncPacket {

    /** 单包允许的最大状态数量, 防止畸形包造成过量分配. */
    public static final int MAX_STATES = 4096;

    private final int entityId;
    private final Map<ResourceLocation, Integer> states;

    public EntityStateSyncPacket(int entityId, Map<ResourceLocation, Integer> states) {
        this.entityId = entityId;
        Objects.requireNonNull(states, "states");
        if (states.size() > MAX_STATES) {
            throw new IllegalArgumentException("Too many entity states in one snapshot: " + states.size());
        }
        LinkedHashMap<ResourceLocation, Integer> copy = new LinkedHashMap<>(states.size());
        for (Map.Entry<ResourceLocation, Integer> state : states.entrySet()) {
            Objects.requireNonNull(state.getKey(), "state id");
            Integer remaining = Objects.requireNonNull(state.getValue(), "remainingTicks");
            if (remaining < -1) {
                throw new IllegalArgumentException("remainingTicks must be -1 or >= 0, got " + remaining);
            }
            copy.put(state.getKey(), remaining);
        }
        this.states = copy.isEmpty() ? Map.of() : Collections.unmodifiableMap(copy);
    }

    public int entityId() {
        return entityId;
    }

    /** 不可变有序状态快照（状态 id 到剩余时长）.
     */
    public Map<ResourceLocation, Integer> states() {
        return states;
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeVarInt(states.size());
        for (Map.Entry<ResourceLocation, Integer> state : states.entrySet()) {
            buffer.writeResourceLocation(state.getKey());
            buffer.writeVarInt(state.getValue());
        }
    }

    public static EntityStateSyncPacket decode(FriendlyByteBuf buffer) {
        int entityId = buffer.readVarInt();
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_STATES) {
            throw new IllegalArgumentException("Invalid entity state snapshot size: " + size);
        }
        LinkedHashMap<ResourceLocation, Integer> states = new LinkedHashMap<>(size);
        for (int index = 0; index < size; index++) {
            ResourceLocation id = buffer.readResourceLocation();
            int remainingTicks = buffer.readVarInt();
            if (remainingTicks < -1) {
                throw new IllegalArgumentException("Invalid remaining ticks " + remainingTicks + " for entity state '" + id + "'");
            }
            states.put(id, remainingTicks);
        }
        return new EntityStateSyncPacket(entityId, states);
    }

    public static void handle(EntityStateSyncPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        int entityId = packet.entityId;
        Map<ResourceLocation, Integer> states = packet.states;
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientEntityStateSync.receive(entityId, states)));
    }
}