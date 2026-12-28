package top.matcha.somatics.common.network;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.stagger.StaggerState;

/**
 * 本库唯一 SimpleChannel：注册部位状态、实体状态与硬直快照同步消息, 后续玩家状态值同步复用同一频道.
 */
public final class SomaticsNetwork {

    private static final String PROTOCOL_VERSION = "3";
    private static final int PART_SYNC_FULL = 0;
    private static final int ENTITY_STATE_SYNC_FULL = 1;
    private static final int STAGGER_SYNC_FULL = 2;
    private static final ResourceLocation CHANNEL_NAME = SomaticsCore.loadResource("main");

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            CHANNEL_NAME,
            (Supplier<String>) () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private SomaticsNetwork() {
    }

    /**
     * 在模组构造阶段注册全部网络消息.
     */
    public static void register() {
        CHANNEL.registerMessage(PART_SYNC_FULL, PartSyncPacket.class,
                PartSyncPacket::encode, PartSyncPacket::decode, PartSyncPacket::handle);
        CHANNEL.registerMessage(ENTITY_STATE_SYNC_FULL, EntityStateSyncPacket.class,
                EntityStateSyncPacket::encode, EntityStateSyncPacket::decode, EntityStateSyncPacket::handle);
        CHANNEL.registerMessage(STAGGER_SYNC_FULL, StaggerSyncPacket.class,
                StaggerSyncPacket::encode, StaggerSyncPacket::decode, StaggerSyncPacket::handle);
    }

    /**
     * 向追踪该宿主（含宿主自身若为玩家）的所有客户端发送完整部位状态快照.
     */
    public static void sendPartSnapshot(LivingEntity host, CompoundTag state) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> host), new PartSyncPacket(host.getId(), state.copy()));
    }

    /**
     * 向指定玩家发送某个宿主的完整部位状态快照.
     */
    public static void sendPartSnapshotTo(ServerPlayer player, LivingEntity host, CompoundTag state) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new PartSyncPacket(host.getId(), state.copy()));
    }

    /**
     * 向追踪该宿主的客户端（若宿主为玩家则含其自身）发送完整实体状态快照.
     */
    public static void sendEntityStateSnapshot(LivingEntity host, Map<ResourceLocation, Integer> states) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> host), new EntityStateSyncPacket(host.getId(), states));
    }

    /**
     * 向指定玩家发送某个宿主的完整实体状态快照.
     */
    public static void sendEntityStateSnapshotTo(ServerPlayer player, LivingEntity host, Map<ResourceLocation, Integer> states) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new EntityStateSyncPacket(host.getId(), states));
    }

    /**
     * 向追踪该宿主的客户端（若宿主为玩家则含其自身）发送完整硬直快照.
     */
    public static void sendStaggerSnapshot(LivingEntity host, List<StaggerState> states) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> host), new StaggerSyncPacket(host.getId(), states));
    }

    /**
     * 向指定玩家发送某个宿主的完整硬直快照.
     */
    public static void sendStaggerSnapshotTo(ServerPlayer player, LivingEntity host, List<StaggerState> states) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new StaggerSyncPacket(host.getId(), states));
    }
}
