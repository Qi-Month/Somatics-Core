package top.matcha.somatics.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.common.state.EntityStateClientCache;

/**
 * 客户端实体状态接收器与服务端权威快照应用：实体尚未到达客户端时暂存并重试,
 * 每 client tick 末本地倒计时, 清理离开客户端世界的实体缓存.
 */
@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, value = Dist.CLIENT)
public final class ClientEntityStateSync {

    private static final Map<Integer, Map<ResourceLocation, Integer>> PENDING = new HashMap<>();

    private ClientEntityStateSync() {
    }

    /**
     * 网络包处理线程转主线程后调用：若实体已存在立即整表覆盖, 否则暂存到客户端 tick 重试.
     */
    public static void receive(int entityId, Map<ResourceLocation, Integer> states) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level != null && level.getEntity(entityId) instanceof LivingEntity) {
            PENDING.remove(entityId);
            EntityStateClientCache.replace(entityId, states);
            return;
        }
        PENDING.put(entityId, states);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        if (!PENDING.isEmpty()) {
            Iterator<Map.Entry<Integer, Map<ResourceLocation, Integer>>> iterator = PENDING.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Integer, Map<ResourceLocation, Integer>> entry = iterator.next();
                if (level.getEntity(entry.getKey()) instanceof LivingEntity) {
                    EntityStateClientCache.replace(entry.getKey(), entry.getValue());
                    iterator.remove();
                } else if (entry.getValue().isEmpty()) {
                    // 空快照对应未出现的实体无需保留；实体若稍后出现也没有任何活跃状态需要恢复.
                    iterator.remove();
                }
            }
        }
        for (Integer entityId : EntityStateClientCache.trackedEntityIds()) {
            if (level.getEntity(entityId) == null) {
                EntityStateClientCache.removeEntity(entityId);
            }
        }
        EntityStateClientCache.tickCountdown();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        PENDING.clear();
        EntityStateClientCache.clearAll();
    }

    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        PENDING.clear();
        EntityStateClientCache.clearAll();
    }
}