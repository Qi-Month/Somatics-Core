package top.matcha.somatics.common.parts;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.api.damage.HealthThresholdEvent;
import top.matcha.somatics.api.damage.HealthThresholdRegistry;
import top.matcha.somatics.api.damage.HealthThresholdRule;
import top.matcha.somatics.api.damage.ResolutionContext;

public class HealthThresholdRuntime {
	// 禁止实例化生命阈值运行期.
	private HealthThresholdRuntime() {
	}

	// 结算后按从高到低顺序发布本次向下跨越的生命阈值事件.
	public static void dispatch(ResolutionContext context, float previousHealth, float currentHealth) {
		if (context == null || context.isPreview() || context.target() == null) {
			return;
		}
		LivingEntity target = context.target();
		float maxHealth = Math.max(0.0F, target.getMaxHealth());
		List<ResolvedThreshold> resolved = new ArrayList<>();
		for (HealthThresholdRule rule : HealthThresholdRegistry.getRules(target.getType())) {
			float absolute = rule.ratio() ? rule.threshold() * maxHealth : rule.threshold();
			if (!Float.isFinite(absolute)) {
				continue;
			}
			resolved.add(new ResolvedThreshold(rule, absolute));
		}
		resolved.sort(Comparator.comparingDouble((ResolvedThreshold entry) -> {
			return entry.value;
		}).reversed());
		for (ResolvedThreshold entry : resolved) {
			if (previousHealth > entry.value && currentHealth <= entry.value) {
				context.publishSettlementEvent(new HealthThresholdEvent(context, entry.rule.id(), previousHealth,
						currentHealth, maxHealth, entry.value));
			}
		}
	}

	private static class ResolvedThreshold {
		private final HealthThresholdRule rule;
		private final float value;

		private ResolvedThreshold(HealthThresholdRule rule, float value) {
			this.rule = rule;
			this.value = value;
		}
	}
}