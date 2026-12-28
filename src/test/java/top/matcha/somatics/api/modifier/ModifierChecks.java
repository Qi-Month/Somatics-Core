package top.matcha.somatics.api.modifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.attribute.AttributeIds;
import top.matcha.somatics.api.damage.DamageChannelKind;
import top.matcha.somatics.api.damage.DamageChannelRegistry;

/**
 * 修正器纯逻辑自检：运算枚举、修正器记录、运算链、通道匹配、防御数学与属性常量.
 */
public final class ModifierChecks {

    private ModifierChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        operationRules(c);
        entryRules(c);
        chainRules(c);
        channelMatchingRules(c);
        defenseMathRules(c);
        attributeIdRules(c);
        rangedAttributeRules(c);
        return c.count();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("somatics_check", path);
    }

    private static void near(CheckSupport c, double expected, double actual, double tolerance, String message) {
        c.check(Double.isFinite(actual) && Math.abs(expected - actual) <= tolerance,
                message + ": expected " + expected + " but was " + actual);
    }

    private static ModifierEntry modifier(String source, ResourceLocation key, ModifierOperation operation,
                                          double value, int priority, int durationTicks) {
        return new ModifierEntry(id(source), key, operation, value, priority, durationTicks);
    }

    private static void operationRules(CheckSupport c) {
        c.equal(110.0D, ModifierOperation.FIXED.apply(100.0D, 10.0D), "FIXED adds value");
        c.equal(40.0D, ModifierOperation.FIXED.apply(100.0D, -60.0D), "FIXED allows negative delta");
        c.equal(120.0D, ModifierOperation.PERCENT.apply(100.0D, 20.0D), "PERCENT +20 scales by 1.20");
        c.equal(50.0D, ModifierOperation.PERCENT.apply(100.0D, -50.0D), "PERCENT -50 halves value");
        c.equal(0.0D, ModifierOperation.PERCENT.apply(0.0D, 20.0D), "PERCENT on zero stays zero");
        c.equal(200.0D, ModifierOperation.MULTIPLY.apply(100.0D, 2.0D), "MULTIPLY multiplies directly");
        c.equal(50.0D, ModifierOperation.MULTIPLY.apply(100.0D, 0.5D), "MULTIPLY accepts fractional factor");
        c.equal(42.0D, ModifierOperation.OVERRIDE.apply(100.0D, 42.0D), "OVERRIDE replaces current value");
        c.equal(4, ModifierOperation.values().length, "operation enum exposes four values");
    }

    private static void entryRules(CheckSupport c) {
        ModifierEntry entry = modifier("source_a", ModifierKeys.ALL_DAMAGE, ModifierOperation.PERCENT, 20.0D, 3, 10);
        c.equal(id("source_a"), entry.sourceId(), "entry keeps source id");
        c.equal(ModifierKeys.ALL_DAMAGE, entry.key(), "entry keeps key");
        c.equal(ModifierOperation.PERCENT, entry.operation(), "entry keeps operation");
        c.equal(20.0D, entry.value(), "entry keeps value");
        c.equal(3, entry.priority(), "entry keeps priority");
        c.equal(10, entry.durationTicks(), "entry keeps duration");
        c.check(!entry.isPermanent(), "positive duration is not permanent");
        c.check(!modifier("source_b", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 1.0D, 0, 0).isPermanent(),
                "zero duration is not permanent");
        c.check(modifier("source_c", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 1.0D, 0, -1).isPermanent(),
                "negative duration is permanent");
        c.check(modifier("source_d", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, -5.0D, Integer.MIN_VALUE, -7).isPermanent(),
                "negative modifier value and extreme priority/duration are accepted");
        c.expectThrows(NullPointerException.class, () -> {
            new ModifierEntry(null, ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 1.0D, 0, 1);
        }, "null source id rejected");
        c.expectThrows(NullPointerException.class, () -> {
            new ModifierEntry(id("source_e"), null, ModifierOperation.FIXED, 1.0D, 0, 1);
        }, "null key rejected");
        c.expectThrows(NullPointerException.class, () -> {
            new ModifierEntry(id("source_f"), ModifierKeys.ALL_DAMAGE, null, 1.0D, 0, 1);
        }, "null operation rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ModifierEntry(id("source_g"), ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, Double.NaN, 0, 1);
        }, "NaN value rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ModifierEntry(id("source_h"), ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, Double.POSITIVE_INFINITY, 0, 1);
        }, "positive infinity value rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ModifierEntry(id("source_i"), ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, Double.NEGATIVE_INFINITY, 0, 1);
        }, "negative infinity value rejected");
    }

    private static void chainRules(CheckSupport c) {
        c.equal(100.0D, ModifierChain.apply(100.0D, List.of()), "empty chain returns initial value");
        ModifierEntry fixed = modifier("p1", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 10.0D, 1, -1);
        ModifierEntry percent = modifier("p2", ModifierKeys.ALL_DAMAGE, ModifierOperation.PERCENT, 20.0D, 2, -1);
        ModifierEntry multiply = modifier("p3", ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, 2.0D, 3, -1);
        List<ModifierEntry> scrambled = List.of(multiply, fixed, percent);
        c.equal(264.0D, ModifierChain.apply(100.0D, scrambled), "priority sorts chain as 100 -> 110 -> 132 -> 264");
        List<ModifierEntry> tieForward = new ArrayList<>();
        tieForward.add(modifier("tie_multiply", ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, 2.0D, 0, -1));
        tieForward.add(modifier("tie_fixed", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 10.0D, 0, -1));
        c.equal(210.0D, ModifierChain.apply(100.0D, tieForward), "same priority keeps registration order: multiply then fixed");
        List<ModifierEntry> tieReversed = new ArrayList<>();
        tieReversed.add(modifier("tie_fixed", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 10.0D, 0, -1));
        tieReversed.add(modifier("tie_multiply", ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, 2.0D, 0, -1));
        c.equal(220.0D, ModifierChain.apply(100.0D, tieReversed), "same priority keeps registration order: fixed then multiply");
        List<ModifierEntry> negativePriority = new ArrayList<>();
        negativePriority.add(modifier("late", ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, 2.0D, 0, -1));
        negativePriority.add(modifier("early", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 10.0D, -5, -1));
        c.equal(220.0D, ModifierChain.apply(100.0D, negativePriority), "negative priority runs before zero priority");
        List<ModifierEntry> overrideChain = new ArrayList<>();
        overrideChain.add(modifier("override_late", ModifierKeys.ALL_DAMAGE, ModifierOperation.PERCENT, 100.0D, 3, -1));
        overrideChain.add(modifier("override_mid", ModifierKeys.ALL_DAMAGE, ModifierOperation.OVERRIDE, 5.0D, 2, -1));
        overrideChain.add(modifier("override_early", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 10.0D, 1, -1));
        c.equal(10.0D, ModifierChain.apply(100.0D, overrideChain), "OVERRIDE discards earlier value and later PERCENT scales it");
        c.equal(-50.0D, ModifierChain.apply(100.0D, List.of(
                modifier("subtract", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, -150.0D, 0, -1))),
                "chain itself does not clamp negative results");
        c.equal(0.0D, ModifierChain.apply(100.0D, List.of(
                modifier("zero", ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, 0.0D, 0, -1),
                modifier("after_zero", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 0.0D, 1, -1))),
                "multiplying by zero yields zero and later FIXED zero keeps it zero");
        c.expectThrows(NullPointerException.class, () -> {
            ModifierChain.apply(100.0D, null);
        }, "null modifier collection rejected");
        List<ModifierEntry> withNull = new ArrayList<>();
        withNull.add(fixed);
        withNull.add(null);
        c.expectThrows(NullPointerException.class, () -> {
            ModifierChain.apply(100.0D, withNull);
        }, "null modifier element rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            ModifierChain.apply(Double.NaN, List.of(fixed));
        }, "NaN initial value rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            ModifierChain.apply(Double.POSITIVE_INFINITY, List.of(fixed));
        }, "infinite initial value rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            ModifierChain.apply(Double.MAX_VALUE, List.of(multiply));
        }, "overflow to infinity rejected");
    }

    private static void channelMatchingRules(CheckSupport c) {
        ResourceLocation customChannel = id("custom_element_channel");
        List<ModifierEntry> modifiers = new ArrayList<>();
        ModifierEntry all = modifier("m_all", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 1.0D, 0, -1);
        ModifierEntry physical = modifier("m_physical", ModifierKeys.PHYSICAL_DAMAGE, ModifierOperation.FIXED, 2.0D, 0, -1);
        ModifierEntry elemental = modifier("m_elemental", ModifierKeys.ELEMENTAL_DAMAGE, ModifierOperation.FIXED, 3.0D, 0, -1);
        ModifierEntry slash = modifier("m_slash", DamageChannelRegistry.SLASH, ModifierOperation.FIXED, 4.0D, 0, -1);
        ModifierEntry fire = modifier("m_fire", DamageChannelRegistry.FIRE, ModifierOperation.FIXED, 5.0D, 0, -1);
        ModifierEntry water = modifier("m_water", DamageChannelRegistry.WATER, ModifierOperation.FIXED, 6.0D, 0, -1);
        ModifierEntry custom = modifier("m_custom", customChannel, ModifierOperation.FIXED, 7.0D, 0, -1);
        ModifierEntry unrelated = modifier("m_unrelated", id("unrelated_key"), ModifierOperation.FIXED, 8.0D, 0, -1);
        modifiers.add(water);
        modifiers.add(all);
        modifiers.add(fire);
        modifiers.add(physical);
        modifiers.add(unrelated);
        modifiers.add(elemental);
        modifiers.add(slash);
        modifiers.add(custom);

        List<ModifierEntry> physicalMatches = ModifierChain.collectForChannel(modifiers, DamageChannelKind.PHYSICAL,
                DamageChannelRegistry.SLASH, null);
        c.equal(3, physicalMatches.size(), "physical channel matches all_damage, kind key and channel id only");
        c.equal(all, physicalMatches.get(0), "matches keep registration order: all_damage first");
        c.equal(physical, physicalMatches.get(1), "matches keep registration order: physical kind second");
        c.equal(slash, physicalMatches.get(2), "matches keep registration order: channel id third");
        c.check(!physicalMatches.contains(fire) && !physicalMatches.contains(water) && !physicalMatches.contains(elemental)
                && !physicalMatches.contains(unrelated) && !physicalMatches.contains(custom),
                "physical channel excludes elemental, other channel, unrelated and custom-channel modifiers");

        List<ModifierEntry> fireMatches = ModifierChain.collectForChannel(modifiers, DamageChannelKind.ELEMENTAL,
                DamageChannelRegistry.FIRE, DamageChannelRegistry.FIRE);
        c.equal(3, fireMatches.size(), "built-in fire channel matches all_damage, elemental kind and fire key exactly once each");
        c.equal(all, fireMatches.get(0), "fire matches: all_damage first");
        c.equal(fire, fireMatches.get(1), "fire matches: fire key registered before elemental kind");
        c.equal(elemental, fireMatches.get(2), "fire matches: elemental kind last by registration order");
        int fireCount = 0;
        for (ModifierEntry modifier : fireMatches) {
            if (modifier.key().equals(DamageChannelRegistry.FIRE)) {
                fireCount++;
            }
        }
        c.equal(1, fireCount, "channel id equal to element id must not apply the same modifier twice");

        List<ModifierEntry> customMatches = ModifierChain.collectForChannel(modifiers, DamageChannelKind.ELEMENTAL,
                customChannel, DamageChannelRegistry.FIRE);
        c.equal(4, customMatches.size(), "custom elemental channel matches all_damage, elemental kind, channel id and element id");
        c.check(customMatches.contains(custom) && customMatches.contains(fire), "custom channel matches both its channel key and element key");
        c.check(!customMatches.contains(water) && !customMatches.contains(physical) && !customMatches.contains(slash),
                "custom channel excludes unrelated keys");

        List<ModifierEntry> noMatches = ModifierChain.collectForChannel(List.of(unrelated), DamageChannelKind.PHYSICAL,
                DamageChannelRegistry.BLUNT, null);
        c.equal(0, noMatches.size(), "unrelated modifiers never match");
        List<ModifierEntry> immutable = ModifierChain.collectForChannel(modifiers, DamageChannelKind.PHYSICAL,
                DamageChannelRegistry.SLASH, null);
        c.expectThrows(UnsupportedOperationException.class, () -> {
            immutable.add(all);
        }, "matched list is immutable");
        c.expectThrows(NullPointerException.class, () -> {
            ModifierChain.collectForChannel(null, DamageChannelKind.PHYSICAL, DamageChannelRegistry.SLASH, null);
        }, "null modifiers rejected by matcher");
        c.expectThrows(NullPointerException.class, () -> {
            ModifierChain.collectForChannel(modifiers, null, DamageChannelRegistry.SLASH, null);
        }, "null kind rejected by matcher");
        c.equal(ModifierKeys.PHYSICAL_DAMAGE, ModifierKeys.kindKey(DamageChannelKind.PHYSICAL), "physical kind key");
        c.equal(ModifierKeys.ELEMENTAL_DAMAGE, ModifierKeys.kindKey(DamageChannelKind.ELEMENTAL), "elemental kind key");
        c.equal(AttributeIds.DEFENSE, ModifierKeys.DEFENSE, "defense modifier key equals defense attribute id");
        c.equal("somatics_core", ModifierKeys.ALL_DAMAGE.getNamespace(), "all_damage namespace");
        c.equal("all_damage", ModifierKeys.ALL_DAMAGE.getPath(), "all_damage path");
        c.equal("physical_damage", ModifierKeys.PHYSICAL_DAMAGE.getPath(), "physical_damage path");
        c.equal("elemental_damage", ModifierKeys.ELEMENTAL_DAMAGE.getPath(), "elemental_damage path");
    }

    private static void defenseMathRules(CheckSupport c) {
        c.equal(0.0D, DefenseMath.clampDefense(-1.0D), "defense clamps negative to 0");
        c.equal(100.0D, DefenseMath.clampDefense(100.0D), "defense within range unchanged");
        c.equal(9999.0D, DefenseMath.clampDefense(10000.0D), "defense clamps above 9999");
        c.equal(-100.0D, DefenseMath.clampResistance(-150.0D), "resistance clamps below -100");
        c.equal(0.0D, DefenseMath.clampResistance(0.0D), "resistance zero unchanged");
        c.equal(100.0D, DefenseMath.clampResistance(150.0D), "resistance clamps above 100");

        List<ModifierEntry> defenseMods = new ArrayList<>();
        defenseMods.add(modifier("d_mul", ModifierKeys.DEFENSE, ModifierOperation.MULTIPLY, 2.0D, 2, -1));
        defenseMods.add(modifier("d_fix", ModifierKeys.DEFENSE, ModifierOperation.FIXED, 50.0D, 1, -1));
        c.equal(300.0D, DefenseMath.effectiveDefense(100.0D, defenseMods), "defense chain applies priority before multiply: (100+50)*2");
        c.equal(0.0D, DefenseMath.effectiveDefense(-50.0D, List.of()), "negative base defense clamps to zero");
        c.equal(9999.0D, DefenseMath.effectiveDefense(0.0D, List.of(
                modifier("d_over", ModifierKeys.DEFENSE, ModifierOperation.OVERRIDE, 20000.0D, 0, -1))),
                "defense chain clamps above 9999");
        c.equal(0.0D, DefenseMath.effectiveDefense(100.0D, List.of(
                modifier("d_sub", ModifierKeys.DEFENSE, ModifierOperation.FIXED, -500.0D, 0, -1))),
                "defense chain clamps below zero");
        c.equal(0.0D, DefenseMath.effectiveDefense(100.0D, List.of(
                modifier("d_over_neg", ModifierKeys.DEFENSE, ModifierOperation.OVERRIDE, -20.0D, 0, -1))),
                "negative OVERRIDE clamps to zero");
        c.equal(50.0D, DefenseMath.effectiveResistance(20.0D, List.of(
                modifier("r_fix", DamageChannelRegistry.FIRE, ModifierOperation.FIXED, 30.0D, 0, -1))),
                "resistance base plus FIXED");
        c.equal(100.0D, DefenseMath.effectiveResistance(0.0D, List.of(
                modifier("r_over", DamageChannelRegistry.FIRE, ModifierOperation.OVERRIDE, 500.0D, 0, -1))),
                "resistance clamps above 100");
        c.equal(-100.0D, DefenseMath.effectiveResistance(0.0D, List.of(
                modifier("r_over_neg", DamageChannelRegistry.FIRE, ModifierOperation.OVERRIDE, -500.0D, 0, -1))),
                "resistance clamps below -100");
        c.equal(100.0D, DefenseMath.effectiveResistance(150.0D, List.of()), "base resistance above range clamps to 100");
        c.equal(-100.0D, DefenseMath.effectiveResistance(-150.0D, List.of()), "base resistance below range clamps to -100");

        c.equal(1.0D, DefenseMath.defenseMultiplier(0.0D), "D=0 multiplier is 1");
        c.equal(0.5D, DefenseMath.defenseMultiplier(100.0D), "D=100 multiplier is 0.5");
        c.equal(0.4D, DefenseMath.defenseMultiplier(150.0D), "D=150 multiplier is 0.4");
        c.equal(1.0D, DefenseMath.defenseMultiplier(-50.0D), "negative D treated as 0");
        near(c, 100.0D / 10099.0D, DefenseMath.defenseMultiplier(9999.0D), 1.0E-12D, "D=9999 multiplier");
        c.equal(1.0D, DefenseMath.resistanceMultiplier(0.0D), "R=0 multiplier is 1");
        near(c, 0.8D, DefenseMath.resistanceMultiplier(20.0D), 1.0E-12D, "R=20 multiplier is 0.8");
        c.equal(0.5D, DefenseMath.resistanceMultiplier(50.0D), "R=50 multiplier is 0.5");
        c.equal(0.0D, DefenseMath.resistanceMultiplier(100.0D), "R=100 multiplier is 0");
        c.equal(2.0D, DefenseMath.resistanceMultiplier(-100.0D), "R=-100 multiplier is 2");
        c.equal(0.0D, DefenseMath.resistanceMultiplier(150.0D), "multiplier clamps at 0 for high resistance");
        c.equal(2.0D, DefenseMath.resistanceMultiplier(-150.0D), "multiplier clamps at 2 for very negative resistance");
        c.equal(0.0D, DefenseMath.resistanceMultiplier(200.0D), "multiplier non-negative");
    }

    private static void attributeIdRules(CheckSupport c) {
        c.equal("somatics_core:defense", AttributeIds.DEFENSE.toString(), "defense attribute id");
        c.equal("somatics_core:fire_resistance", AttributeIds.FIRE_RESISTANCE.toString(), "fire resistance attribute id");
        c.equal("somatics_core:water_resistance", AttributeIds.WATER_RESISTANCE.toString(), "water resistance attribute id");
        c.equal("somatics_core:thunder_resistance", AttributeIds.THUNDER_RESISTANCE.toString(), "thunder resistance attribute id");
        c.equal("somatics_core:ice_resistance", AttributeIds.ICE_RESISTANCE.toString(), "ice resistance attribute id");
        c.equal("somatics_core:dragon_resistance", AttributeIds.DRAGON_RESISTANCE.toString(), "dragon resistance attribute id");
        c.equal(0.0D, AttributeIds.DEFAULT_VALUE, "attribute default value is zero");
        c.equal(0.0D, AttributeIds.DEFENSE_MIN, "defense minimum");
        c.equal(9999.0D, AttributeIds.DEFENSE_MAX, "defense maximum");
        c.equal(-100.0D, AttributeIds.RESISTANCE_MIN, "resistance minimum");
        c.equal(100.0D, AttributeIds.RESISTANCE_MAX, "resistance maximum");
        Map<ResourceLocation, ResourceLocation> mapping = AttributeIds.RESISTANCE_ATTRIBUTE_BY_ELEMENT;
        c.equal(5, mapping.size(), "five built-in resistance attributes are mapped");
        c.equal(AttributeIds.FIRE_RESISTANCE, mapping.get(DamageChannelRegistry.FIRE), "fire element maps to fire_resistance");
        c.equal(AttributeIds.WATER_RESISTANCE, mapping.get(DamageChannelRegistry.WATER), "water element maps to water_resistance");
        c.equal(AttributeIds.THUNDER_RESISTANCE, mapping.get(DamageChannelRegistry.THUNDER), "thunder element maps to thunder_resistance");
        c.equal(AttributeIds.ICE_RESISTANCE, mapping.get(DamageChannelRegistry.ICE), "ice element maps to ice_resistance");
        c.equal(AttributeIds.DRAGON_RESISTANCE, mapping.get(DamageChannelRegistry.DRAGON), "dragon element maps to dragon_resistance");
        Optional<ResourceLocation> fireAttribute = AttributeIds.resistanceAttributeFor(DamageChannelRegistry.FIRE);
        c.check(fireAttribute.isPresent() && fireAttribute.get().equals(AttributeIds.FIRE_RESISTANCE), "resistanceAttributeFor resolves built-in element");
        c.check(AttributeIds.resistanceAttributeFor(id("custom_element")).isEmpty(), "custom element has no built-in resistance attribute");
        c.expectThrows(NullPointerException.class, () -> {
            AttributeIds.resistanceAttributeFor(null);
        }, "null element id rejected");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            mapping.put(id("new_element"), id("new_resistance"));
        }, "resistance mapping is immutable");
    }

    private static void rangedAttributeRules(CheckSupport c) {
        RangedAttribute defense = new RangedAttribute("attribute.somatics_core.defense", AttributeIds.DEFAULT_VALUE,
                AttributeIds.DEFENSE_MIN, AttributeIds.DEFENSE_MAX);
        c.equal(0.0D, defense.getDefaultValue(), "defense RangedAttribute default 0");
        c.equal(0.0D, defense.getMinValue(), "defense RangedAttribute min 0");
        c.equal(9999.0D, defense.getMaxValue(), "defense RangedAttribute max 9999");
        c.equal(0.0D, defense.sanitizeValue(-25.0D), "vanilla RangedAttribute clamps defense below min");
        c.equal(5000.0D, defense.sanitizeValue(5000.0D), "vanilla RangedAttribute keeps in-range defense");
        c.equal(9999.0D, defense.sanitizeValue(12000.0D), "vanilla RangedAttribute clamps defense above max");
        c.equal("attribute.somatics_core.defense", defense.getDescriptionId(), "defense description id");
        RangedAttribute fire = new RangedAttribute("attribute.somatics_core.fire_resistance", AttributeIds.DEFAULT_VALUE,
                AttributeIds.RESISTANCE_MIN, AttributeIds.RESISTANCE_MAX);
        c.equal(0.0D, fire.getDefaultValue(), "resistance RangedAttribute default 0");
        c.equal(-100.0D, fire.getMinValue(), "resistance RangedAttribute min -100");
        c.equal(100.0D, fire.getMaxValue(), "resistance RangedAttribute max 100");
        c.equal(-100.0D, fire.sanitizeValue(-250.0D), "vanilla RangedAttribute clamps resistance below min");
        c.equal(100.0D, fire.sanitizeValue(250.0D), "vanilla RangedAttribute clamps resistance above max");
        c.equal(35.0D, fire.sanitizeValue(35.0D), "vanilla RangedAttribute keeps in-range resistance");
        c.equal("defense", AttributeIds.DEFENSE.getPath(), "defense attribute path");
    }
}