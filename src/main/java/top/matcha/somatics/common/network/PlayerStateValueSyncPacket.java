package top.matcha.somatics.common.network;

import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import top.matcha.somatics.client.ClientPlayerStateValueSync;

public class PlayerStateValueSyncPacket {
	private final int entityId;
	private final CompoundTag data;

	// 构造一次玩家状态值完整快照同步包.
	public PlayerStateValueSyncPacket(int entityId, CompoundTag data) {
		this.entityId = entityId;
		this.data = Objects.requireNonNull(data, "data").copy();
	}

	// 返回目标玩家实体网络 id.
	public int entityId() {
		return entityId;
	}

	// 返回快照标签副本.
	public CompoundTag data() {
		return data.copy();
	}

	// 将玩家实体 id 与快照写入网络缓冲区.
	public void encode(FriendlyByteBuf buffer) {
		buffer.writeVarInt(entityId);
		buffer.writeNbt(data.copy());
	}

	// 从网络缓冲区解码玩家状态值快照.
	public static PlayerStateValueSyncPacket decode(FriendlyByteBuf buffer) {
		int entityId = buffer.readVarInt();
		CompoundTag data = buffer.readNbt();
		return new PlayerStateValueSyncPacket(entityId, data == null ? new CompoundTag() : data);
	}

	// 在主线程把快照交给客户端玩家状态值缓存.
	public static void handle(PlayerStateValueSyncPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
		NetworkEvent.Context context = contextSupplier.get();
		context.setPacketHandled(true);
		int entityId = packet.entityId;
		CompoundTag data = packet.data.copy();
		context.enqueueWork(() -> {
			DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> {
				return () -> {
					ClientPlayerStateValueSync.receive(entityId, data);
				};
			});
		});
	}
}