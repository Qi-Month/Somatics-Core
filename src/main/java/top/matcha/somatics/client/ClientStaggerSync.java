package top.matcha.somatics.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.stagger.StaggerState;
import top.matcha.somatics.common.stagger.StaggerClientCache;

/**
 * 客户端硬直接收器：应用服务端完整快照、反序列化后重试、每 client tick 本地倒计时清理.
 */
@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, value = Dist.CLIENT)
public final class ClientStaggerSync {

    private static final Map<Integer, List<StaggerState>> PENDING = new HashMap<>();

    private ClientStaggerSync() {
    }

    /** 网络包处理线程转主线程后调用：实体存在则立即覆盖, 否则暂存到客户端 tick 重试. */
    public static void receive(int entityId, List<StaggerState> states) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level != null && level.getEntity(entityId) instanceof LivingEntity) {
            PENDING.remove(entityId);
            StaggerClientCache.replace(entityId, states);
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
            Iterator<Map.Entry<Integer, List<StaggerState>>> iterator = PENDING.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Integer, List<StaggerState>> entry = iterator.next();
                if (level.getEntity(entry.getKey()) instanceof LivingEntity) {
                    StaggerClientCache.replace(entry.getKey(), entry.getValue());
                    iterator.remove();
                } else if (entry.getValue().isEmpty()) {
                    iterator.remove();
                }
            }
        }
        for (Integer entityId : StaggerClientCache.trackedEntityIds()) {
            if (level.getEntity(entityId) == null) {
                StaggerClientCache.removeEntity(entityId);
            }
        }
        StaggerClientCache.tickCountdown();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        PENDING.clear();
        StaggerClientCache.clearAll();
    }

    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        PENDING.clear();
        StaggerClientCache.clearAll();
    }
}