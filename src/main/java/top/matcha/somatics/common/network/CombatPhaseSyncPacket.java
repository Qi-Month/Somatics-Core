package top.matcha.somatics.common.network;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.client.ClientCombatPhaseSync;

public class CombatPhaseSyncPacket {
	private final int entityId;
	private final @Nullable ResourceLocation phaseId;

	// 构造一次完整阶段快照同步包.
	public CombatPhaseSyncPacket(int entityId, @Nullable ResourceLocation phaseId) {
		this.entityId = entityId;
		this.phaseId = phaseId;
	}

	// 返回目标实体网络 id.
	public int entityId() {
		return entityId;
	}

	// 返回当前阶段 id，无阶段时为空.
	public @Nullable ResourceLocation phaseId() {
		return phaseId;
	}

	// 将实体 id 与阶段 id 写入网络缓冲区.
	public void encode(FriendlyByteBuf buffer) {
		buffer.writeVarInt(entityId);
		buffer.writeBoolean(phaseId != null);
		if (phaseId != null) {
			buffer.writeResourceLocation(phaseId);
		}
	}

	// 从网络缓冲区解码阶段快照.
	public static CombatPhaseSyncPacket decode(FriendlyByteBuf buffer) {
		int entityId = buffer.readVarInt();
		ResourceLocation phaseId = buffer.readBoolean() ? buffer.readResourceLocation() : null;
		return new CombatPhaseSyncPacket(entityId, phaseId);
	}

	// 在主线程把阶段快照交给客户端缓存.
	public static void handle(CombatPhaseSyncPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
		NetworkEvent.Context context = contextSupplier.get();
		context.setPacketHandled(true);
		context.enqueueWork(() -> {
			DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> {
				return () -> {
					ClientCombatPhaseSync.receive(packet.entityId, packet.phaseId);
				};
			});
		});
	}
}