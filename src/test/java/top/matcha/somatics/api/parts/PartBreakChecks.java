package top.matcha.somatics.api.parts;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import top.matcha.somatics.api.CheckSupport;

public class PartBreakChecks {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("somatics_core", "step9_break/" + path);
	}

	// 运行部位破坏规则、奖励、遗体与剥取注册检查.
	public static int run() {
		CheckSupport c = new CheckSupport();
		rules(c);
		rewards(c);
		corpseAndCarve(c);
		return c.count();
	}

	private static void rules(CheckSupport c) {
		PartBreakRule allow = PartBreakRule.allowAll();
		c.check(!allow.immune(), "default rule not immune");
		c.equal(1.0D, allow.damageMultiplier(), "default multiplier");
		c.check(allow.allowedDamageTypeTags().isEmpty(), "default tags empty");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new PartBreakRule(Set.of(), Set.of(), -1.0D, false, null);
		}, "negative multiplier rejected");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new PartBreakRule(Set.of(), Set.of(), Double.NaN, false, null);
		}, "non-finite multiplier rejected");
		PartBreakRule custom = new PartBreakRule(Set.of(id("slash")), Set.of(id("heavy")),
				0.5D, true, (target, part, context) -> {
					return true;
				});
		c.check(custom.immune(), "custom immune flag kept");
		c.equal(0.5D, custom.damageMultiplier(), "custom multiplier kept");
		PartBreakApi.clearRulesForTests();
		PartBreakApi.registerRule(EntityType.PIG, id("head"), 0, custom);
		c.check(PartBreakApi.getRule(EntityType.PIG, id("head"), 0).isPresent(), "rule registered");
		c.check(PartBreakApi.getRule(EntityType.PIG, id("head"), 1).isEmpty(), "stage key exact");
		PartBreakApi.registerRule(EntityType.PIG, id("body"), 0, allow);
		c.equal(2, PartBreakApi.getAllRules().size(), "rule snapshot size");
		c.expectThrows(IllegalStateException.class, () -> {
			PartBreakApi.registerRule(EntityType.PIG, id("head"), 0, allow);
		}, "duplicate rule rejected");
		PartBreakApi.clearRulesForTests();
		c.check(PartBreakApi.getAllRules().isEmpty(), "rules cleared");
	}

	private static void rewards(CheckSupport c) {
		PartBreakRewardRegistry.clearForTests();
		PartBreakReward item = PartBreakReward.item(new ItemStack(Items.STONE), new net.minecraft.world.phys.Vec3(0.0D, 1.0D, 0.0D));
		PartBreakReward table = PartBreakReward.lootTable(id("loot"));
		c.equal(PartBreakRewardType.ITEM, item.type(), "item reward type");
		c.equal(PartBreakRewardType.LOOT_TABLE, table.type(), "loot reward type");
		c.expectThrows(IllegalArgumentException.class, () -> {
			PartBreakReward.item(ItemStack.EMPTY);
		}, "empty item reward rejected");
		PartBreakRewardRegistry.register(EntityType.PIG, id("head"), 0, List.of(item));
		PartBreakRewardRegistry.append(EntityType.PIG, id("head"), 0, table);
		c.equal(2, PartBreakRewardRegistry.get(EntityType.PIG, id("head"), 0).size(), "reward append");
		c.expectThrows(IllegalStateException.class, () -> {
			PartBreakRewardRegistry.register(EntityType.PIG, id("head"), 0, List.of());
		}, "duplicate reward list rejected");
		PartBreakRewardRegistry.clearForTests();
		c.check(PartBreakRewardRegistry.get(EntityType.PIG, id("head"), 0).isEmpty(), "rewards cleared");
	}

	private static void corpseAndCarve(CheckSupport c) {
		CorpseRegistry.clearForTests();
		CarveRegistry.clearForTests();
		CorpseRegistry.register(EntityType.PIG, (level, host, source, pos) -> {
			return null;
		});
		c.check(CorpseRegistry.get(EntityType.PIG).isPresent(), "corpse spawner registered");
		c.equal(CorpseRegistry.DEFAULT_LIFETIME_TICKS, CorpseRegistry.getLifetimeTicks(EntityType.PIG).orElse(-1), "default corpse lifetime");
		CorpseRegistry.register(EntityType.COW, (level, host, source, pos) -> {
			return null;
		}, 1200);
		c.equal(1200, CorpseRegistry.getLifetimeTicks(EntityType.COW).orElse(-1), "custom corpse lifetime");
		c.expectThrows(IllegalArgumentException.class, () -> {
			CorpseRegistry.register(EntityType.SHEEP, (level, host, source, pos) -> {
				return null;
			}, 0);
		}, "non-positive corpse lifetime rejected");
		c.expectThrows(IllegalStateException.class, () -> {
			CorpseRegistry.register(EntityType.PIG, (level, host, source, pos) -> {
				return null;
			});
		}, "duplicate corpse spawner rejected");
		PartBreakReward reward = PartBreakReward.item(new ItemStack(Items.APPLE));
		CarveRegistry.register(EntityType.PIG, 2, List.of(reward));
		CarveRegistry.register(EntityType.COW, 0, List.of());
		c.expectThrows(IllegalStateException.class, () -> {
			CarveRegistry.register(EntityType.PIG, 1, List.of());
		}, "duplicate carve definition rejected");
		c.expectThrows(IllegalArgumentException.class, () -> {
			CarveRegistry.register(EntityType.SHEEP, -1, List.of());
		}, "negative carve count rejected");
		CarveRegistry.addCountModifier((player, sourceType, baseCount, corpse) -> {
			return baseCount + 1;
		});
		c.equal(3, CarveRegistry.applyCountModifiers(null, EntityType.PIG, 2, null), "carve modifier chain");
		c.equal(2, CarveRegistry.get(EntityType.PIG).orElseThrow().baseCount(), "carve base count");
		CarveRegistry.clearForTests();
		CorpseRegistry.clearForTests();
		c.check(CorpseRegistry.get(EntityType.PIG).isEmpty(), "corpse registry cleared");
	}
}