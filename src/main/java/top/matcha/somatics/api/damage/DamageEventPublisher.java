package top.matcha.somatics.api.damage;

import net.minecraftforge.eventbus.api.Event;

@FunctionalInterface
public interface DamageEventPublisher {

	DamageEventPublisher NOOP = (event) -> {
	};

	// 发布一个事件.
	void post(Event event);
}