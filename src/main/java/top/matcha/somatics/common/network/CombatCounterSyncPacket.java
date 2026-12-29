package top.matcha.somatics.common.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import top.matcha.somatics.api.counter.CombatCounterState;
import top.matcha.somatics.api.counter.CounterScope;
import top.matcha.somatics.client.ClientCombatCounterSync;

public class CombatCounterSyncPacket {
	public static final int MAX_ENTRIES = 4096;
	public static final int MAX_THRESHOLDS = 64;

	private final int entityId;
	private final List<CombatCounterState> states;

	// 构造一次完整计数器状态同步包.
	public CombatCounterSyncPacket(int entityId, List<CombatCounterState> states) {
		this.entityId = entityId;
		Objects.requireNonNull(states, "states");
		if (states.size() > MAX_ENTRIES) {
			throw new IllegalArgumentException("Too many counters in one snapshot: " + states.size());
		}
		List<CombatCounterState> copy = new ArrayList<>(states.size());
		for (CombatCounterState state : states) {
			Objects.requireNonNull(state, "state");
			if (state.effectiveThresholds().size() > MAX_THRESHOLDS) {
				throw new IllegalArgumentException("Too many thresholds for counter " + state.counterId());
			}
			copy.add(state);
		}
		this.states = List.copyOf(copy);
	}

	// 返回目标实体网络 id.
	public int entityId() {
		return entityId;
	}

	// 返回不可变有序计数器快照.
	public List<CombatCounterState> states() {
		return states;
	}

	// 将完整计数器快照写入网络缓冲区.
	public void encode(FriendlyByteBuf buffer) {
		buffer.writeVarInt(entityId);
		buffer.writeVarInt(states.size());
		for (CombatCounterState state : states) {
			buffer.writeBoolean(state.scope() == CounterScope.PART);
			if (state.scope() == CounterScope.PART) {
				buffer.writeResourceLocation(state.partId());
			}
			buffer.writeResourceLocation(state.counterId());
			buffer.writeFloat(state.value());
			buffer.writeVarInt(state.resistanceLayers());
			buffer.writeVarInt(state.decayDelayRemaining());
			buffer.writeVarInt(state.effectiveThresholds().size());
			for (Float threshold : state.effectiveThresholds()) {
				buffer.writeFloat(threshold);
			}
		}
	}

	// 从网络缓冲区解码完整计数器快照.
	public static CombatCounterSyncPacket decode(FriendlyByteBuf buffer) {
		int entityId = buffer.readVarInt();
		int size = buffer.readVarInt();
		if (size < 0 || size > MAX_ENTRIES) {
			throw new IllegalArgumentException("Invalid combat counter snapshot size: " + size);
		}
		List<CombatCounterState> states = new ArrayList<>(size);
		for (int index = 0; index < size; index++) {
			boolean part = buffer.readBoolean();
			ResourceLocation partId = part ? buffer.readResourceLocation() : null;
			ResourceLocation counterId = buffer.readResourceLocation();
			float value = buffer.readFloat();
			int layers = buffer.readVarInt();
			int delay = buffer.readVarInt();
			int thresholdCount = buffer.readVarInt();
			if (thresholdCount < 0 || thresholdCount > MAX_THRESHOLDS) {
				throw new IllegalArgumentException("Invalid threshold count: " + thresholdCount);
			}
			List<Float> thresholds = new ArrayList<>(thresholdCount);
			for (int thresholdIndex = 0; thresholdIndex < thresholdCount; thresholdIndex++) {
				thresholds.add(buffer.readFloat());
			}
			states.add(new CombatCounterState(part ? CounterScope.PART : CounterScope.ENTITY, partId, counterId, value, layers, delay, thresholds));
		}
		return new CombatCounterSyncPacket(entityId, states);
	}

	// 在主线程中把快照交给客户端缓存处理.
	public static void handle(CombatCounterSyncPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
		NetworkEvent.Context context = contextSupplier.get();
		context.setPacketHandled(true);
		int entityId = packet.entityId;
		List<CombatCounterState> states = packet.states;
		context.enqueueWork(() -> {
			DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> {
				return () -> {
					ClientCombatCounterSync.receive(entityId, states);
				};
			});
		});
	}
}