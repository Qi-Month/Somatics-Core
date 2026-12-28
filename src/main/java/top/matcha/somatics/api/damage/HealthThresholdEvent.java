package top.matcha.somatics.api.damage;

import java.util.Objects;
import net.minecraftforge.eventbus.api.Event;

/**
 * 总血阈值事件（第 4 步为事件骨架, 接入生命结算后发布）.
 */
public class HealthThresholdEvent extends Event {

    private final ResolutionContext context;
    private final float health;
    private final float maxHealth;

    public HealthThresholdEvent(ResolutionContext context, float health, float maxHealth) {
        this.context = Objects.requireNonNull(context, "context");
        if (!Float.isFinite(health) || !Float.isFinite(maxHealth)) {
            throw new IllegalArgumentException("Health values must be finite");
        }
        this.health = health;
        this.maxHealth = maxHealth;
    }

    public ResolutionContext getContext() {
        return context;
    }

    public float getHealth() {
        return health;
    }

    public float getMaxHealth() {
        return maxHealth;
    }
}