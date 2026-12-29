package top.matcha.somatics.common.network;

import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import top.matcha.somatics.client.ClientShieldSync;

public class ShieldSyncPacket {
	private final int entityId;
	private final CompoundTag data;

	// 构造一次完整护盾快照同步包.
	public ShieldSyncPacket(int entityId, CompoundTag data) {
		this.entityId = entityId;
		this.data = Objects.requireNonNull(data, "data").copy();
	}

	// 返回目标实体网络 id.
	public int entityId() {
		return entityId;
	}

	// 返回护盾快照标签副本.
	public CompoundTag data() {
		return data.copy();
	}

	// 将实体 id 与护盾标签写入网络缓冲区.
	public void encode(FriendlyByteBuf buffer) {
		buffer.writeVarInt(entityId);
		buffer.writeNbt(data.copy());
	}

	// 从网络缓冲区解码护盾快照.
	public static ShieldSyncPacket decode(FriendlyByteBuf buffer) {
		int entityId = buffer.readVarInt();
		CompoundTag data = buffer.readNbt();
		return new ShieldSyncPacket(entityId, data == null ? new CompoundTag() : data);
	}

	// 在主线程把快照交给客户端护盾缓存.
	public static void handle(ShieldSyncPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
		NetworkEvent.Context context = contextSupplier.get();
		context.setPacketHandled(true);
		int entityId = packet.entityId;
		CompoundTag data = packet.data.copy();
		context.enqueueWork(() -> {
			DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> {
				return () -> {
					ClientShieldSync.receive(entityId, data);
				};
			});
		});
	}
}