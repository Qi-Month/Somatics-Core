package top.matcha.somatics.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.common.parts.PartAttachment;
import top.matcha.somatics.common.parts.PartAttachments;

/**
 * 客户端部位状态接收器：处理同步包, 实体尚未到达客户端时暂存并在客户端 tick 重试.
 */
@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, value = Dist.CLIENT)
public final class ClientPartSync {

    private static final Map<Integer, CompoundTag> PENDING = new HashMap<>();

    private ClientPartSync() {
    }

    /**
     * 网络包处理线程转主线程后调用.
     */
    public static void receive(int entityId, CompoundTag state) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            PENDING.put(entityId, state);
            return;
        }
        Entity entity = level.getEntity(entityId);
        if (entity instanceof LivingEntity living) {
            apply(living, state);
        } else {
            PENDING.put(entityId, state);
        }
    }

    private static void apply(LivingEntity host, CompoundTag state) {
        PartAttachment attachment = PartAttachments.getOrCreate(host);
        if (attachment != null) {
            attachment.applySnapshot(state);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PENDING.isEmpty()) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Iterator<Map.Entry<Integer, CompoundTag>> iterator = PENDING.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, CompoundTag> entry = iterator.next();
            Entity entity = level.getEntity(entry.getKey());
            if (entity instanceof LivingEntity living) {
                apply(living, entry.getValue());
                iterator.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        PENDING.clear();
    }
}
