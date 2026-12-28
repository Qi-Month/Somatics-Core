package top.matcha.somatics.api.damage;

import net.minecraftforge.eventbus.api.Event;

/**
 * 管线事件发布出口：运行期使用 Forge 事件总线, 纯 JVM 自检可注入记录器.
 */
@FunctionalInterface
public interface DamageEventPublisher {

    /** 不发布任何事件（纯计算或预览使用的静默出口）. */
    DamageEventPublisher NOOP = event -> {
    };

    /**
     * 发布一个事件.
     *
     * @param event 待发布的 Forge 事件
     */
    void post(Event event);
}