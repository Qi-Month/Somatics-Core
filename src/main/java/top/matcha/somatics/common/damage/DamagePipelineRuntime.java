package top.matcha.somatics.common.damage;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.damage.DamageDedupeTable;
import top.matcha.somatics.api.damage.DamageEventPublisher;

/**
 * 受击管线的运行期去重表与 Forge 事件发布出口.
 *
 * <p>按标准事件订阅方式由本类自身标注 {@code @Mod.EventBusSubscriber} 与 {@code @SubscribeEvent};
 * 服务端 tick 末清空去重表, 停服时再次清空.</p>
 */
@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DamagePipelineRuntime {

    private static final DamageDedupeTable DEDUPE_TABLE = new DamageDedupeTable();
    private static final DamageEventPublisher PUBLISHER = event -> {
        MinecraftForge.EVENT_BUS.post(event);
    };

    private DamagePipelineRuntime() {
    }

    /**
     * 返回全局去重表.
     *
     * @return 去重表
     */
    public static DamageDedupeTable dedupeTable() {
        return DEDUPE_TABLE;
    }

    /**
     * 返回把事件发布到 Forge 事件总线的发布器.
     *
     * @return 事件发布器
     */
    public static DamageEventPublisher publisher() {
        return PUBLISHER;
    }

    /**
     * 服务端 tick 末清空去重表.
     *
     * @param event Forge 服务端 tick 事件
     */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        DEDUPE_TABLE.clear();
    }

    /**
     * 服务器停止时清空去重表.
     *
     * @param event Forge 服务器停止事件
     */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        DEDUPE_TABLE.clear();
    }
}