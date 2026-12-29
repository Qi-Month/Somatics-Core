package top.matcha.somatics.common.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.counter.CombatCounterState;
import top.matcha.somatics.api.stagger.StaggerState;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public class SomaticsNetwork {
	private static final String PROTOCOL_VERSION = "6";
	private static final int PART_SYNC_FULL = 0;
	private static final int ENTITY_STATE_SYNC_FULL = 1;
	private static final int STAGGER_SYNC_FULL = 2;
	private static final int COMBAT_COUNTER_SYNC_FULL = 3;
	private static final int MODIFIER_SYNC_FULL = 4;
	private static final int SHIELD_SYNC_FULL = 5;
	private static final int COMBAT_PHASE_SYNC_FULL = 6;
	private static final int PLAYER_STATE_VALUE_SYNC_FULL = 7;
	private static final int AUTHORITATIVE_HIT_FEEDBACK = 8;
	private static final ResourceLocation CHANNEL_NAME = SomaticsCore.loadResource("main");

	public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
			CHANNEL_NAME,
			(Supplier<String>) () -> {
				return PROTOCOL_VERSION;
			},
			PROTOCOL_VERSION::equals,
			PROTOCOL_VERSION::equals);

	private SomaticsNetwork() {
	}

	// 在模组构造阶段注册全部网络消息.
	public static void register() {
		CHANNEL.registerMessage(PART_SYNC_FULL, PartSyncPacket.class,
				PartSyncPacket::encode, PartSyncPacket::decode, PartSyncPacket::handle);
		CHANNEL.registerMessage(ENTITY_STATE_SYNC_FULL, EntityStateSyncPacket.class,
				EntityStateSyncPacket::encode, EntityStateSyncPacket::decode, EntityStateSyncPacket::handle);
		CHANNEL.registerMessage(STAGGER_SYNC_FULL, StaggerSyncPacket.class,
				StaggerSyncPacket::encode, StaggerSyncPacket::decode, StaggerSyncPacket::handle);
		CHANNEL.registerMessage(COMBAT_COUNTER_SYNC_FULL, CombatCounterSyncPacket.class,
				CombatCounterSyncPacket::encode, CombatCounterSyncPacket::decode, CombatCounterSyncPacket::handle);
		CHANNEL.registerMessage(MODIFIER_SYNC_FULL, ModifierSyncPacket.class,
				ModifierSyncPacket::encode, ModifierSyncPacket::decode, ModifierSyncPacket::handle);
		CHANNEL.registerMessage(SHIELD_SYNC_FULL, ShieldSyncPacket.class,
				ShieldSyncPacket::encode, ShieldSyncPacket::decode, ShieldSyncPacket::handle);
		CHANNEL.registerMessage(COMBAT_PHASE_SYNC_FULL, CombatPhaseSyncPacket.class,
				CombatPhaseSyncPacket::encode, CombatPhaseSyncPacket::decode, CombatPhaseSyncPacket::handle);
		CHANNEL.registerMessage(PLAYER_STATE_VALUE_SYNC_FULL, PlayerStateValueSyncPacket.class,
				PlayerStateValueSyncPacket::encode, PlayerStateValueSyncPacket::decode, PlayerStateValueSyncPacket::handle);
		CHANNEL.registerMessage(AUTHORITATIVE_HIT_FEEDBACK, AuthoritativeHitFeedbackPacket.class,
				AuthoritativeHitFeedbackPacket::encode, AuthoritativeHitFeedbackPacket::decode,
				AuthoritativeHitFeedbackPacket::handle);
	}

	// 向追踪该宿主（含宿主自身若为玩家）的所有客户端发送完整部位状态快照.
	public static void sendPartSnapshot(LivingEntity host, CompoundTag state) {
		CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> {
			return host;
		}), new PartSyncPacket(host.getId(), state.copy()));
	}

	// 向指定玩家发送某个宿主的完整部位状态快照.
	public static void sendPartSnapshotTo(ServerPlayer player, LivingEntity host, CompoundTag state) {
		CHANNEL.send(PacketDistributor.PLAYER.with(() -> {
			return player;
		}), new PartSyncPacket(host.getId(), state.copy()));
	}

	// 向追踪该宿主的客户端（若宿主为玩家则含其自身）发送完整实体状态快照.
	public static void sendEntityStateSnapshot(LivingEntity host, Map<ResourceLocation, Integer> states) {
		CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> {
			return host;
		}), new EntityStateSyncPacket(host.getId(), states));
	}

	// 向指定玩家发送某个宿主的完整实体状态快照.
	public static void sendEntityStateSnapshotTo(ServerPlayer player, LivingEntity host, Map<ResourceLocation, Integer> states) {
		CHANNEL.send(PacketDistributor.PLAYER.with(() -> {
			return player;
		}), new EntityStateSyncPacket(host.getId(), states));
	}

	// 向追踪该宿主的客户端（若宿主为玩家则含其自身）发送完整硬直快照.
	public static void sendStaggerSnapshot(LivingEntity host, List<StaggerState> states) {
		CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> {
			return host;
		}), new StaggerSyncPacket(host.getId(), states));
	}

	// 向指定玩家发送某个宿主的完整硬直快照.
	public static void sendStaggerSnapshotTo(ServerPlayer player, LivingEntity host, List<StaggerState> states) {
		CHANNEL.send(PacketDistributor.PLAYER.with(() -> {
			return player;
		}), new StaggerSyncPacket(host.getId(), states));
	}

	// 向追踪该宿主的客户端发送完整计数器快照.
	public static void sendCombatCounterSnapshot(LivingEntity host, List<CombatCounterState> states) {
		CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> {
			return host;
		}), new CombatCounterSyncPacket(host.getId(), states));
	}

	// 向指定玩家发送某个宿主的完整计数器快照.
	public static void sendCombatCounterSnapshotTo(ServerPlayer player, LivingEntity host, List<CombatCounterState> states) {
		CHANNEL.send(PacketDistributor.PLAYER.with(() -> {
			return player;
		}), new CombatCounterSyncPacket(host.getId(), states));
	}

	// 向追踪宿主的客户端发送修正器完整快照.
	public static void sendModifierSnapshot(LivingEntity host, CompoundTag data) {
		CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> {
			return host;
		}), new ModifierSyncPacket(host.getId(), data));
	}

	// 向指定玩家发送宿主的修正器完整快照.
	public static void sendModifierSnapshotTo(ServerPlayer player, LivingEntity host, CompoundTag data) {
		CHANNEL.send(PacketDistributor.PLAYER.with(() -> {
			return player;
		}), new ModifierSyncPacket(host.getId(), data));
	}

	// 向追踪宿主的客户端发送护盾完整快照.
	public static void sendShieldSnapshot(LivingEntity host, CompoundTag data) {
		CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> {
			return host;
		}), new ShieldSyncPacket(host.getId(), data));
	}

	// 向指定玩家发送宿主的护盾完整快照.
	public static void sendShieldSnapshotTo(ServerPlayer player, LivingEntity host, CompoundTag data) {
		CHANNEL.send(PacketDistributor.PLAYER.with(() -> {
			return player;
		}), new ShieldSyncPacket(host.getId(), data));
	}

	// 向追踪宿主的客户端发送战斗阶段完整快照.
	public static void sendCombatPhaseSnapshot(LivingEntity host, ResourceLocation phaseId) {
		CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> {
			return host;
		}), new CombatPhaseSyncPacket(host.getId(), phaseId));
	}

	// 向指定玩家发送宿主的战斗阶段完整快照.
	public static void sendCombatPhaseSnapshotTo(ServerPlayer player, LivingEntity host, ResourceLocation phaseId) {
		CHANNEL.send(PacketDistributor.PLAYER.with(() -> {
			return player;
		}), new CombatPhaseSyncPacket(host.getId(), phaseId));
	}

	// 向玩家自身发送玩家状态值完整快照.
	public static void sendPlayerStateValueSnapshot(ServerPlayer player, CompoundTag data) {
		CHANNEL.send(PacketDistributor.PLAYER.with(() -> {
			return player;
		}), new PlayerStateValueSyncPacket(player.getId(), data.copy()));
	}

	// 向发起攻击的玩家回传服务端权威命中反馈.
	public static void sendAuthoritativeHitFeedback(ServerPlayer player, AuthoritativeHitFeedbackPacket packet) {
		CHANNEL.send(PacketDistributor.PLAYER.with(() -> {
			return player;
		}), packet);
	}
}