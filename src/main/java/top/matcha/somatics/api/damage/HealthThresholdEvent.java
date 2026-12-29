package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

public class HealthThresholdEvent extends Event {
	private final ResolutionContext context;
	private final @Nullable ResourceLocation ruleId;
	private final float previousHealth;
	private final float health;
	private final float maxHealth;
	private final float threshold;

	// 兼容旧构造的无规则生命阈值事件.
	public HealthThresholdEvent(ResolutionContext context, float health, float maxHealth) {
		this(context, null, health, health, maxHealth, health);
	}

	// 构造携带规则与跨越前后生命值的不可取消通知事件.
	public HealthThresholdEvent(ResolutionContext context, @Nullable ResourceLocation ruleId,
			float previousHealth, float health, float maxHealth, float threshold) {
		this.context = Objects.requireNonNull(context, "context");
		if (!Float.isFinite(health) || !Float.isFinite(maxHealth)) {
			throw new IllegalArgumentException("Health values must be finite");
		}
		this.ruleId = ruleId;
		this.previousHealth = previousHealth;
		this.health = health;
		this.maxHealth = maxHealth;
		this.threshold = threshold;
	}

	// 返回本次命中上下文.
	public ResolutionContext getContext() {
		return context;
	}

	// 返回跨越的阈值规则 id，旧构造为空.
	public @Nullable ResourceLocation getRuleId() {
		return ruleId;
	}

	// 返回跨越前的生命值.
	public float getPreviousHealth() {
		return previousHealth;
	}

	// 返回跨越后的生命值.
	public float getHealth() {
		return health;
	}

	// 返回最大生命值.
	public float getMaxHealth() {
		return maxHealth;
	}

	// 返回规则对应的绝对阈值.
	public float getThreshold() {
		return threshold;
	}
}