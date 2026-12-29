package top.matcha.somatics.api.damage;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import top.matcha.somatics.api.CheckSupport;

public class HealthThresholdChecks {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("somatics_core", "step9_health/" + path);
	}

	// 运行生命阈值规则与注册检查.
	public static int run() {
		CheckSupport c = new CheckSupport();
		HealthThresholdRule ratio = HealthThresholdRule.ratio(id("half"), 0.5F);
		c.check(ratio.ratio(), "ratio rule flag");
		c.equal(0.5F, ratio.threshold(), "ratio threshold kept");
		HealthThresholdRule absolute = HealthThresholdRule.absolute(id("flat"), 20.0F);
		c.check(!absolute.ratio(), "absolute rule flag");
		c.expectThrows(IllegalArgumentException.class, () -> {
			HealthThresholdRule.ratio(id("bad_high"), 1.5F);
		}, "ratio above one rejected");
		c.expectThrows(IllegalArgumentException.class, () -> {
			HealthThresholdRule.absolute(id("bad_neg"), -1.0F);
		}, "negative absolute threshold rejected");
		c.expectThrows(IllegalArgumentException.class, () -> {
			HealthThresholdRule.absolute(id("bad_nan"), Float.NaN);
		}, "non-finite threshold rejected");
		HealthThresholdRegistry.clearForTests();
		HealthThresholdRegistry.register(EntityType.PIG, ratio, absolute);
		c.equal(2, HealthThresholdRegistry.getRules(EntityType.PIG).size(), "health rules registered");
		c.expectThrows(IllegalStateException.class, () -> {
			HealthThresholdRegistry.register(EntityType.PIG, HealthThresholdRule.absolute(id("half"), 1.0F));
		}, "duplicate health threshold rejected");
		HealthThresholdRegistry.clearForTests();
		c.check(HealthThresholdRegistry.getRules(EntityType.PIG).isEmpty(), "health rules cleared");
		return c.count();
	}
}