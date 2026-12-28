package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.modifier.DefenseMath;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;
import top.matcha.somatics.api.modifier.ModifierOperation;

/**
 * 纯 Java 伤害数值内核自检：管线文档 4.4 节示例、防御/耐性边界、修正器顺序、通道匹配与取整规则.
 */
public final class DamageCalculatorChecks {

    private static final ResourceLocation CUSTOM_CHANNEL = ResourceLocation.fromNamespaceAndPath("somatics_check", "holy_element_channel");
    private static final ResourceLocation CUSTOM_ELEMENT = ResourceLocation.fromNamespaceAndPath("somatics_check", "holy");
    private static final ResourceLocation UNRELATED_KEY = ResourceLocation.fromNamespaceAndPath("somatics_check", "unrelated_key");
    private static final double TOLERANCE = 1.0E-9D;

    private DamageCalculatorChecks() {
    }

    public static int run() {
        ensureCustomChannel();
        CheckSupport c = new CheckSupport();
        physicalRules(c);
        elementalRules(c);
        fixedAndPercentRules(c);
        roundingRules(c);
        modifierChainRules(c);
        channelKeyMatchingRules(c);
        statChainRules(c);
        validationRules(c);
        return c.count();
    }

    private static void ensureCustomChannel() {
        if (!DamageChannelRegistry.isRegistered(CUSTOM_CHANNEL)) {
            DamageChannelRegistry.register(CUSTOM_CHANNEL, new DamageChannelDefinition(CUSTOM_CHANNEL, DamageChannelKind.ELEMENTAL, null));
        }
    }

    private static ResourceLocation source(String name) {
        return ResourceLocation.fromNamespaceAndPath("somatics_check", "calc_source_" + name);
    }

    private static Set<DamageFlag> flagsOf(DamageFlag... flags) {
        EnumSet<DamageFlag> set = EnumSet.noneOf(DamageFlag.class);
        for (DamageFlag flag : flags) {
            set.add(flag);
        }
        return set;
    }

    private static DamageChannelEntry slash(float raw, DamageFlag... flags) {
        return new DamageChannelEntry(DamageChannelRegistry.SLASH, raw, DamageChannelRegistry.SLASH, null, flagsOf(flags));
    }

    private static DamageChannelEntry fire(float raw, DamageFlag... flags) {
        return new DamageChannelEntry(DamageChannelRegistry.FIRE, raw, DamageChannelRegistry.FIRE, null, flagsOf(flags));
    }

    private static DamageChannelEntry water(float raw, DamageFlag... flags) {
        return new DamageChannelEntry(DamageChannelRegistry.WATER, raw, DamageChannelRegistry.WATER, null, flagsOf(flags));
    }

    private static DamageChannelEntry blunt(float raw, DamageFlag... flags) {
        return new DamageChannelEntry(DamageChannelRegistry.BLUNT, raw, DamageChannelRegistry.BLUNT, null, flagsOf(flags));
    }

    private static DamageChannelEntry custom(float raw, DamageFlag... flags) {
        return new DamageChannelEntry(CUSTOM_CHANNEL, raw, CUSTOM_CHANNEL, CUSTOM_ELEMENT, flagsOf(flags));
    }

    private static ModifierEntry modifier(String sourceName, ResourceLocation key, ModifierOperation operation,
                                          double value, int priority) {
        return new ModifierEntry(source(sourceName), key, operation, value, priority, -1);
    }

    private static ModifierEntry modifier(String sourceName, ResourceLocation key, ModifierOperation operation, double value) {
        return modifier(sourceName, key, operation, value, 0);
    }

    private static Map<ResourceLocation, Double> stats(Object... pairs) {
        Map<ResourceLocation, Double> map = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            map.put((ResourceLocation) pairs[index], (Double) pairs[index + 1]);
        }
        return map;
    }

    private static Map<ResourceLocation, Integer> hitzones(Object... pairs) {
        Map<ResourceLocation, Integer> map = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            map.put((ResourceLocation) pairs[index], (Integer) pairs[index + 1]);
        }
        return map;
    }

    private static DamageCalculationResult calculate(double maxHealth, List<DamageChannelEntry> entries,
                                                     Map<ResourceLocation, Double> baseStats,
                                                     List<ModifierEntry> statModifiers,
                                                     Map<ResourceLocation, Integer> hitzonePercents,
                                                     List<ModifierEntry> damageTakenModifiers) {
        DamagePacket packet = DamagePacket.of(null, null, entries, null);
        DamageCalculationInput input = new DamageCalculationInput(maxHealth, baseStats, statModifiers, hitzonePercents,
                damageTakenModifiers);
        return DamageCalculator.calculate(packet, input);
    }

    private static DamageCalculationResult simple(List<DamageChannelEntry> entries, Map<ResourceLocation, Double> baseStats,
                                                  Map<ResourceLocation, Integer> hitzonePercents) {
        return calculate(100.0D, entries, baseStats, List.of(), hitzonePercents, List.of());
    }

    private static ChannelDamageResult single(DamageChannelEntry entry, Map<ResourceLocation, Double> baseStats, int hitzonePercent) {
        return simple(List.of(entry), baseStats, hitzones(entry.channelId(), hitzonePercent)).channels().get(0);
    }

    private static void near(CheckSupport c, double expected, double actual, String message) {
        c.check(Double.isFinite(actual) && Math.abs(expected - actual) <= TOLERANCE,
                message + ": expected " + expected + " but was " + actual);
    }

    private static void physicalRules(CheckSupport c) {
        DamageCalculationResult example = simple(List.of(slash(45.0F)), stats(ModifierKeys.DEFENSE, 150.0D),
                hitzones(DamageChannelRegistry.SLASH, 60));
        ChannelDamageResult channel = example.channels().get(0);
        c.equal(DamageChannelRegistry.SLASH, channel.channelId(), "single physical channel keeps channel id");
        near(c, 27.0D, channel.afterHitzone(), "45 * 60 / 100 = 27 after hitzone");
        near(c, 10.8D, channel.afterDefense(), "27 * 100 / 250 = 10.8 after defense");
        near(c, 10.8D, channel.afterResistance(), "physical afterResistance equals afterDefense");
        near(c, 10.8D, channel.afterModifiers(), "no modifiers keeps 10.8");
        c.equal(11, channel.finalDamage(), "10.8 rounds half up to 11");
        c.equal(11, example.totalFinalDamage(), "total is 11");

        ChannelDamageResult zeroDefense = single(slash(100.0F), stats(ModifierKeys.DEFENSE, 0.0D), 100);
        near(c, 100.0D, zeroDefense.afterDefense(), "D=0 gives multiplier 1");
        c.equal(100, zeroDefense.finalDamage(), "D=0 full damage");

        ChannelDamageResult hundredDefense = single(slash(100.0F), stats(ModifierKeys.DEFENSE, 100.0D), 100);
        near(c, 50.0D, hundredDefense.afterDefense(), "D=100 gives multiplier 0.5");
        c.equal(50, hundredDefense.finalDamage(), "D=100 half damage rounded to 50");

        ChannelDamageResult maxDefense = single(slash(1.0F), stats(ModifierKeys.DEFENSE, 9999.0D), 100);
        near(c, 100.0D / 10099.0D, maxDefense.afterDefense(), "D=9999 multiplier on 1 raw");
        c.equal(1, maxDefense.finalDamage(), "positive fraction below 0.5 still has minimum 1");

        ChannelDamageResult ignoreDefense = single(slash(50.0F, DamageFlag.IGNORE_DEFENSE), stats(ModifierKeys.DEFENSE, 100.0D), 50);
        near(c, 25.0D, ignoreDefense.afterHitzone(), "IGNORE_DEFENSE still applies hitzone");
        near(c, 25.0D, ignoreDefense.afterDefense(), "IGNORE_DEFENSE skips defense multiplier");
        c.equal(25, ignoreDefense.finalDamage(), "IGNORE_DEFENSE final 25");

        ChannelDamageResult ignoreHitzone = single(slash(50.0F, DamageFlag.IGNORE_HITZONE), stats(ModifierKeys.DEFENSE, 100.0D), 0);
        near(c, 50.0D, ignoreHitzone.afterHitzone(), "IGNORE_HITZONE skips a zero hitzone");
        near(c, 25.0D, ignoreHitzone.afterDefense(), "IGNORE_HITZONE still applies defense");
        c.equal(25, ignoreHitzone.finalDamage(), "IGNORE_HITZONE final 25");

        ChannelDamageResult noHitzoneEntry = single(slash(80.0F), stats(ModifierKeys.DEFENSE, 0.0D), 100);
        DamageCalculationResult defaultHitzone = simple(List.of(slash(80.0F)), stats(ModifierKeys.DEFENSE, 0.0D), Map.of());
        near(c, 80.0D, defaultHitzone.channels().get(0).afterHitzone(), "missing hitzone entry defaults to 100");
        c.equal(80, defaultHitzone.channels().get(0).finalDamage(), "default hitzone final 80");
        c.equal(80, noHitzoneEntry.finalDamage(), "explicit 100 hitzone matches default");

        DamageCalculationResult physicalIgnoresResistance = calculate(100.0D, List.of(slash(100.0F)),
                stats(ModifierKeys.DEFENSE, 0.0D, DamageChannelRegistry.FIRE, 100.0D), List.of(), hitzones(DamageChannelRegistry.SLASH, 100),
                List.of());
        c.equal(100, physicalIgnoresResistance.channels().get(0).finalDamage(), "physical channel is not reduced by elemental resistance");
        near(c, 100.0D, physicalIgnoresResistance.channels().get(0).afterDefense(), "physical channel unaffected by fire resistance 100");
    }

    private static void elementalRules(CheckSupport c) {
        DamageCalculationResult example = simple(List.of(slash(40.0F), fire(20.0F)),
                stats(ModifierKeys.DEFENSE, 50.0D, DamageChannelRegistry.FIRE, 20.0D),
                hitzones(DamageChannelRegistry.SLASH, 80, DamageChannelRegistry.FIRE, 25));
        c.equal(2, example.channels().size(), "multi-channel result keeps two channels");
        c.equal(DamageChannelRegistry.SLASH, example.channels().get(0).channelId(), "first channel order preserved");
        c.equal(DamageChannelRegistry.FIRE, example.channels().get(1).channelId(), "second channel order preserved");
        ChannelDamageResult physical = example.channels().get(0);
        near(c, 32.0D, physical.afterHitzone(), "physical 40 * 0.8 = 32");
        near(c, 32.0D * 100.0D / 150.0D, physical.afterDefense(), "physical 32 * 100 / 150 = 21.333");
        c.equal(21, physical.finalDamage(), "physical 21.333 rounds to 21");
        ChannelDamageResult elemental = example.channels().get(1);
        near(c, 5.0D, elemental.afterHitzone(), "fire 20 * 0.25 = 5");
        near(c, 5.0D, elemental.afterDefense(), "elemental afterDefense equals afterHitzone");
        near(c, 4.0D, elemental.afterResistance(), "fire 5 * (100-20)/100 = 4");
        c.equal(4, elemental.finalDamage(), "fire final 4");
        c.equal(25, example.totalFinalDamage(), "multi-channel total 21 + 4 = 25");

        ChannelDamageResult half = single(fire(100.0F), stats(ModifierKeys.DEFENSE, 9999.0D, DamageChannelRegistry.FIRE, 50.0D), 100);
        near(c, 100.0D, half.afterDefense(), "elemental channel ignores defense attribute");
        near(c, 50.0D, half.afterResistance(), "R=50 gives multiplier 0.5");
        c.equal(50, half.finalDamage(), "R=50 fire final 50");

        ChannelDamageResult immune = single(fire(100.0F), stats(DamageChannelRegistry.FIRE, 100.0D), 100);
        c.equal(0.0D, immune.afterResistance(), "R=100 gives multiplier 0");
        c.equal(0, immune.finalDamage(), "zero from immunity does not trigger minimum 1");

        ChannelDamageResult vulnerable = single(fire(100.0F), stats(DamageChannelRegistry.FIRE, -100.0D), 100);
        near(c, 200.0D, vulnerable.afterResistance(), "R=-100 gives multiplier 2");
        c.equal(200, vulnerable.finalDamage(), "vulnerable fire final 200");

        ChannelDamageResult ignoreResistance = single(fire(50.0F, DamageFlag.IGNORE_RESISTANCE), stats(DamageChannelRegistry.FIRE, 100.0D), 50);
        near(c, 25.0D, ignoreResistance.afterHitzone(), "IGNORE_RESISTANCE still applies hitzone");
        near(c, 25.0D, ignoreResistance.afterResistance(), "IGNORE_RESISTANCE skips resistance multiplier");
        c.equal(25, ignoreResistance.finalDamage(), "IGNORE_RESISTANCE final 25");

        ChannelDamageResult ignoreHitzone = single(fire(50.0F, DamageFlag.IGNORE_HITZONE), stats(DamageChannelRegistry.FIRE, 100.0D), 0);
        near(c, 50.0D, ignoreHitzone.afterHitzone(), "IGNORE_HITZONE skips zero hitzone on elemental");
        c.equal(0.0D, ignoreHitzone.afterResistance(), "IGNORE_HITZONE still applies immunity R=100");
        c.equal(0, ignoreHitzone.finalDamage(), "immune with ignored hitzone final 0");

        ChannelDamageResult otherElement = single(water(100.0F), stats(DamageChannelRegistry.FIRE, 100.0D), 100);
        c.equal(100, otherElement.finalDamage(), "fire resistance does not affect water channel");

        DamageCalculationResult customWithStatModifier = calculate(100.0D, List.of(custom(100.0F)), Map.of(),
                List.of(modifier("custom_res", CUSTOM_ELEMENT, ModifierOperation.FIXED, 50.0D)),
                hitzones(CUSTOM_CHANNEL, 100), List.of());
        near(c, 50.0D, customWithStatModifier.channels().get(0).afterResistance(), "custom element base 0 plus modifier 50 gives multiplier 0.5");
        c.equal(50, customWithStatModifier.channels().get(0).finalDamage(), "custom element final 50");
    }

    private static void fixedAndPercentRules(CheckSupport c) {
        DamageCalculationResult fixedPlain = calculate(100.0D, List.of(slash(50.0F, DamageFlag.FIXED)),
                stats(ModifierKeys.DEFENSE, 9999.0D, DamageChannelRegistry.FIRE, 100.0D), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 0), List.of());
        ChannelDamageResult fixed = fixedPlain.channels().get(0);
        near(c, 50.0D, fixed.afterHitzone(), "FIXED skips hitzone (even zero)");
        near(c, 50.0D, fixed.afterDefense(), "FIXED skips defense");
        near(c, 50.0D, fixed.afterResistance(), "FIXED skips resistance");
        near(c, 50.0D, fixed.afterModifiers(), "FIXED base remains 50");
        c.equal(50, fixed.finalDamage(), "fixed 50 final 50");
        c.equal(50, fixedPlain.totalFinalDamage(), "fixed 50 total 50");

        DamageCalculationResult ignoreHitzoneFixed = calculate(100.0D, List.of(slash(50.0F, DamageFlag.FIXED, DamageFlag.IGNORE_SHIELD)),
                stats(), List.of(), hitzones(DamageChannelRegistry.SLASH, 0), List.of());
        c.equal(50, ignoreHitzoneFixed.totalFinalDamage(), "FIXED with IGNORE_SHIELD still uses numeric kernel baseline 50");

        DamageCalculationResult percent = calculate(200.0D, List.of(slash(5.0F, DamageFlag.PERCENT_MAX_HEALTH)),
                stats(ModifierKeys.DEFENSE, 9999.0D, DamageChannelRegistry.FIRE, 100.0D), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 0), List.of());
        ChannelDamageResult percentChannel = percent.channels().get(0);
        near(c, 10.0D, percentChannel.afterHitzone(), "200 * 5 / 100 = 10 base for percent max health");
        near(c, 10.0D, percentChannel.afterDefense(), "PERCENT_MAX_HEALTH skips defense");
        near(c, 10.0D, percentChannel.afterResistance(), "PERCENT_MAX_HEALTH skips resistance");
        near(c, 10.0D, percentChannel.afterModifiers(), "PERCENT_MAX_HEALTH base 10 before modifiers");
        c.equal(10, percent.channels().get(0).finalDamage(), "percent final 10");
        c.equal(10, percent.totalFinalDamage(), "percent total 10");

        DamageCalculationResult negativeHealth = calculate(-50.0D, List.of(slash(20.0F, DamageFlag.PERCENT_MAX_HEALTH)),
                stats(), List.of(), hitzones(DamageChannelRegistry.SLASH, 100), List.of());
        c.equal(0.0D, negativeHealth.channels().get(0).afterModifiers(), "negative max health is clamped to zero for percent damage");
        c.equal(0, negativeHealth.totalFinalDamage(), "negative max health percent final 0");

        DamageCalculationResult percentModifier = calculate(200.0D, List.of(fire(5.0F, DamageFlag.PERCENT_MAX_HEALTH)),
                stats(DamageChannelRegistry.FIRE, 100.0D), List.of(), hitzones(DamageChannelRegistry.FIRE, 0),
                List.of(modifier("percent_all", ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, 0.5D)));
        near(c, 5.0D, percentModifier.channels().get(0).afterModifiers(), "PERCENT_MAX_HEALTH still participates in damage modifiers (10 * 0.5)");
        c.equal(5, percentModifier.totalFinalDamage(), "percent with modifier final 5");

        DamageCalculationResult fixedModifier = calculate(100.0D, List.of(slash(50.0F, DamageFlag.FIXED)),
                stats(ModifierKeys.DEFENSE, 9999.0D), List.of(), hitzones(DamageChannelRegistry.SLASH, 0),
                List.of(modifier("fixed_all", ModifierKeys.ALL_DAMAGE, ModifierOperation.PERCENT, 100.0D)));
        near(c, 100.0D, fixedModifier.channels().get(0).afterModifiers(), "FIXED still gets all_damage PERCENT +100");
        c.equal(100, fixedModifier.totalFinalDamage(), "fixed with PERCENT +100 final 100");
    }

    private static void roundingRules(CheckSupport c) {
        c.equal(1, simple(List.of(slash(0.4F)), stats(), hitzones(DamageChannelRegistry.SLASH, 100)).channels().get(0).finalDamage(),
                "positive 0.4 rounds to 0 then minimum applies: 1");
        c.equal(1, simple(List.of(slash(0.5F)), stats(), hitzones(DamageChannelRegistry.SLASH, 100)).channels().get(0).finalDamage(),
                "0.5 rounds half up to 1");
        c.equal(1, simple(List.of(slash(1.4F)), stats(), hitzones(DamageChannelRegistry.SLASH, 100)).channels().get(0).finalDamage(),
                "1.4 rounds to 1");
        c.equal(2, simple(List.of(slash(1.5F)), stats(), hitzones(DamageChannelRegistry.SLASH, 100)).channels().get(0).finalDamage(),
                "1.5 rounds half up to 2");
        c.equal(3, simple(List.of(slash(2.5F)), stats(), hitzones(DamageChannelRegistry.SLASH, 100)).channels().get(0).finalDamage(),
                "2.5 rounds half up to 3");
        c.equal(0, simple(List.of(slash(0.0F)), stats(), hitzones(DamageChannelRegistry.SLASH, 100)).channels().get(0).finalDamage(),
                "strict zero final 0");
        DamageCalculationResult twoFractions = simple(List.of(slash(0.4F), fire(0.4F)), stats(), hitzones(DamageChannelRegistry.SLASH, 100, DamageChannelRegistry.FIRE, 100));
        c.equal(1, twoFractions.channels().get(0).finalDamage(), "first fraction rounds independently to 1");
        c.equal(1, twoFractions.channels().get(1).finalDamage(), "second fraction rounds independently to 1");
        c.equal(2, twoFractions.totalFinalDamage(), "two channels sum after per-channel rounding: 2");

        DamageCalculationResult zeroAfterHitzone = calculate(100.0D, List.of(slash(50.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 0), List.of());
        c.equal(0, zeroAfterHitzone.totalFinalDamage(), "zero hitzone final 0");

        DamageCalculationResult negativeModifier = calculate(100.0D, List.of(slash(10.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 100),
                List.of(modifier("neg_all", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, -20.0D)));
        c.equal(0, negativeModifier.totalFinalDamage(), "negative modified channel strictly zero is not raised to 1");

        DamageCalculationResult modifierBeforeRounding = calculate(100.0D, List.of(slash(50.0F, DamageFlag.FIXED)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 0),
                List.of(modifier("mod_before_round", ModifierKeys.ALL_DAMAGE, ModifierOperation.PERCENT, 100.0D)));
        near(c, 100.0D, modifierBeforeRounding.channels().get(0).afterModifiers(), "fixed 50 doubled by modifier to 100");
        c.equal(100, modifierBeforeRounding.totalFinalDamage(), "modified fixed damage final 100");
    }

    private static void modifierChainRules(CheckSupport c) {
        List<ModifierEntry> scrambled = List.of(
                modifier("p3", ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, 2.0D, 3),
                modifier("p1", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 10.0D, 1),
                modifier("p2", ModifierKeys.ALL_DAMAGE, ModifierOperation.PERCENT, 20.0D, 2));
        DamageCalculationResult ordered = calculate(100.0D, List.of(slash(100.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 100), scrambled);
        near(c, 264.0D, ordered.channels().get(0).afterModifiers(), "priority chain 100 -> 110 -> 132 -> 264");
        c.equal(264, ordered.totalFinalDamage(), "priority chain final 264");

        DamageCalculationResult tieForward = calculate(100.0D, List.of(slash(100.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 100),
                List.of(modifier("tie_mul", ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, 2.0D, 0),
                        modifier("tie_fix", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 10.0D, 0)));
        near(c, 210.0D, tieForward.channels().get(0).afterModifiers(), "same priority keeps registration order (multiply then fixed): 210");
        DamageCalculationResult tieReverse = calculate(100.0D, List.of(slash(100.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 100),
                List.of(modifier("tie_fix", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 10.0D, 0),
                        modifier("tie_mul", ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, 2.0D, 0)));
        near(c, 220.0D, tieReverse.channels().get(0).afterModifiers(), "same priority keeps registration order (fixed then multiply): 220");

        DamageCalculationResult negative = calculate(100.0D, List.of(slash(100.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 100),
                List.of(modifier("neg_mul", ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, -1.0D)));
        c.equal(0.0D, negative.channels().get(0).afterModifiers(), "damage modifier chain clamps negative result to zero");
        c.equal(0, negative.totalFinalDamage(), "negative modified damage final 0");

        DamageCalculationResult allDamage = calculate(100.0D, List.of(slash(50.0F), fire(50.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 100, DamageChannelRegistry.FIRE, 100),
                List.of(modifier("all", ModifierKeys.ALL_DAMAGE, ModifierOperation.PERCENT, 100.0D)));
        c.equal(100, allDamage.channels().get(0).finalDamage(), "all_damage applies to physical channel");
        c.equal(100, allDamage.channels().get(1).finalDamage(), "all_damage applies to elemental channel");
        c.equal(200, allDamage.totalFinalDamage(), "all_damage total 200");

        DamageCalculationResult physicalOnly = calculate(100.0D, List.of(slash(50.0F), fire(50.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 100, DamageChannelRegistry.FIRE, 100),
                List.of(modifier("physical", ModifierKeys.PHYSICAL_DAMAGE, ModifierOperation.MULTIPLY, 2.0D)));
        c.equal(100, physicalOnly.channels().get(0).finalDamage(), "physical_damage doubles slash");
        c.equal(50, physicalOnly.channels().get(1).finalDamage(), "physical_damage leaves fire unchanged");
        c.equal(150, physicalOnly.totalFinalDamage(), "physical_damage total 150");

        DamageCalculationResult elementalOnly = calculate(100.0D, List.of(slash(50.0F), fire(50.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 100, DamageChannelRegistry.FIRE, 100),
                List.of(modifier("elemental", ModifierKeys.ELEMENTAL_DAMAGE, ModifierOperation.MULTIPLY, 2.0D)));
        c.equal(50, elementalOnly.channels().get(0).finalDamage(), "elemental_damage leaves slash unchanged");
        c.equal(100, elementalOnly.channels().get(1).finalDamage(), "elemental_damage doubles fire");
        c.equal(150, elementalOnly.totalFinalDamage(), "elemental_damage total 150");

        DamageCalculationResult fixedIgnore = calculate(100.0D, List.of(slash(50.0F, DamageFlag.FIXED)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 0),
                List.of(modifier("fixed_mul", ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, 3.0D)));
        near(c, 150.0D, fixedIgnore.channels().get(0).afterModifiers(), "fixed damage still passes through damage modifier chain");
        c.equal(150, fixedIgnore.totalFinalDamage(), "fixed damage with modifier final 150");
    }

    private static void channelKeyMatchingRules(CheckSupport c) {
        DamageCalculationResult channelKey = calculate(100.0D, List.of(slash(50.0F), blunt(50.0F), fire(50.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 100, DamageChannelRegistry.BLUNT, 100, DamageChannelRegistry.FIRE, 100),
                List.of(modifier("slash_key", DamageChannelRegistry.SLASH, ModifierOperation.MULTIPLY, 2.0D)));
        c.equal(100, channelKey.channels().get(0).finalDamage(), "channel id key doubles slash only");
        c.equal(50, channelKey.channels().get(1).finalDamage(), "channel id key does not affect blunt");
        c.equal(50, channelKey.channels().get(2).finalDamage(), "channel id key does not affect fire");
        c.equal(200, channelKey.totalFinalDamage(), "channel id key total 200");

        DamageCalculationResult elementKey = calculate(100.0D, List.of(fire(50.0F), water(50.0F), slash(50.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.FIRE, 100, DamageChannelRegistry.WATER, 100, DamageChannelRegistry.SLASH, 100),
                List.of(modifier("fire_key", DamageChannelRegistry.FIRE, ModifierOperation.MULTIPLY, 2.0D)));
        c.equal(100, elementKey.channels().get(0).finalDamage(), "element id key doubles fire");
        c.equal(50, elementKey.channels().get(1).finalDamage(), "element id key leaves water unchanged");
        c.equal(50, elementKey.channels().get(2).finalDamage(), "element id key leaves physical unchanged");
        c.equal(200, elementKey.totalFinalDamage(), "element id key total 200");

        DamageCalculationResult onceOnly = calculate(100.0D, List.of(fire(100.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.FIRE, 100),
                List.of(modifier("fire_once", DamageChannelRegistry.FIRE, ModifierOperation.PERCENT, 100.0D)));
        near(c, 200.0D, onceOnly.channels().get(0).afterModifiers(), "built-in fire key applies once though channelId equals elementId");
        c.equal(200, onceOnly.totalFinalDamage(), "built-in fire single application final 200");

        DamageCalculationResult customMatches = calculate(100.0D, List.of(custom(100.0F)), stats(), List.of(),
                hitzones(CUSTOM_CHANNEL, 100),
                List.of(modifier("custom_all", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 0.0D, 0),
                        modifier("custom_channel", CUSTOM_CHANNEL, ModifierOperation.FIXED, 10.0D, 1),
                        modifier("custom_element", CUSTOM_ELEMENT, ModifierOperation.MULTIPLY, 2.0D, 2)));
        near(c, 220.0D, customMatches.channels().get(0).afterModifiers(), "custom channel gets all_damage, channel-id key and element-id key in priority order");
        c.equal(220, customMatches.totalFinalDamage(), "custom channel final 220");

        DamageCalculationResult unrelated = calculate(100.0D, List.of(slash(50.0F), fire(50.0F)), stats(), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 100, DamageChannelRegistry.FIRE, 100),
                List.of(modifier("unrelated", UNRELATED_KEY, ModifierOperation.MULTIPLY, 10.0D)));
        c.equal(50, unrelated.channels().get(0).finalDamage(), "unrelated modifier key ignored for physical");
        c.equal(50, unrelated.channels().get(1).finalDamage(), "unrelated modifier key ignored for elemental");
        c.equal(100, unrelated.totalFinalDamage(), "unrelated modifier key total 100");
    }

    private static void statChainRules(CheckSupport c) {
        List<ModifierEntry> defenseMods = List.of(
                modifier("def_mul", ModifierKeys.DEFENSE, ModifierOperation.MULTIPLY, 2.0D, 2),
                modifier("def_fix", ModifierKeys.DEFENSE, ModifierOperation.FIXED, 50.0D, 1));
        ChannelDamageResult defenseChain = singleWithMods(slash(100.0F), stats(ModifierKeys.DEFENSE, 100.0D), defenseMods, 100);
        near(c, 25.0D, defenseChain.afterDefense(), "defense base 100 + FIXED 50 then MULTIPLY 2 => D=300 => 100*100/400=25");
        c.equal(25, defenseChain.finalDamage(), "defense chain final 25");

        ChannelDamageResult resistanceChain = singleWithMods(fire(100.0F), stats(DamageChannelRegistry.FIRE, 20.0D),
                List.of(modifier("res_fix", DamageChannelRegistry.FIRE, ModifierOperation.FIXED, 30.0D, 0)), 100);
        near(c, 50.0D, resistanceChain.afterResistance(), "fire resistance 20 + 30 => R=50 => multiplier 0.5");
        c.equal(50, resistanceChain.finalDamage(), "resistance chain final 50");

        ChannelDamageResult highClamp = singleWithMods(fire(100.0F), stats(),
                List.of(modifier("res_high", DamageChannelRegistry.FIRE, ModifierOperation.OVERRIDE, 500.0D, 0)), 100);
        c.equal(0.0D, highClamp.afterResistance(), "resistance chain OVERRIDE 500 clamps to 100 => multiplier 0");
        c.equal(0, highClamp.finalDamage(), "clamped resistance 100 final 0");

        ChannelDamageResult lowClamp = singleWithMods(fire(100.0F), stats(),
                List.of(modifier("res_low", DamageChannelRegistry.FIRE, ModifierOperation.OVERRIDE, -500.0D, 0)), 100);
        near(c, 200.0D, lowClamp.afterResistance(), "resistance chain OVERRIDE -500 clamps to -100 => multiplier 2");
        c.equal(200, lowClamp.finalDamage(), "clamped resistance -100 final 200");

        ChannelDamageResult wrongKeyStat = singleWithMods(slash(100.0F), stats(ModifierKeys.DEFENSE, 100.0D),
                List.of(modifier("fire_stat", DamageChannelRegistry.FIRE, ModifierOperation.FIXED, 1000.0D, 0)), 100);
        near(c, 50.0D, wrongKeyStat.afterDefense(), "fire resistance modifier does not alter physical defense");
        c.equal(50, wrongKeyStat.finalDamage(), "unrelated stat key final 50");

        ChannelDamageResult defenseLowClamp = singleWithMods(slash(100.0F), stats(ModifierKeys.DEFENSE, 100.0D),
                List.of(modifier("def_sub", ModifierKeys.DEFENSE, ModifierOperation.FIXED, -500.0D, 0)), 100);
        near(c, 100.0D, defenseLowClamp.afterDefense(), "defense chain below zero clamps to D=0 => multiplier 1");
        c.equal(100, defenseLowClamp.finalDamage(), "clamped defense zero final 100");

        ChannelDamageResult defenseHighClamp = singleWithMods(slash(100.0F), stats(),
                List.of(modifier("def_over", ModifierKeys.DEFENSE, ModifierOperation.OVERRIDE, 20000.0D, 0)), 100);
        near(c, DefenseMath.defenseMultiplier(9999.0D) * 100.0D, defenseHighClamp.afterDefense(), "defense OVERRIDE 20000 clamps to 9999");
        c.equal(1, defenseHighClamp.finalDamage(), "D=9999 on 100 raw yields about 0.99 rounded to 1");
    }

    private static ChannelDamageResult singleWithMods(DamageChannelEntry entry, Map<ResourceLocation, Double> baseStats,
                                                      List<ModifierEntry> statModifiers, int hitzonePercent) {
        DamageCalculationResult result = calculate(100.0D, List.of(entry), baseStats, statModifiers,
                hitzones(entry.channelId(), hitzonePercent), List.of());
        return result.channels().get(0);
    }

    private static void validationRules(CheckSupport c) {
        DamageCalculationInput baseline = DamageCalculationInput.baseline(20.0D, 150.0D);
        c.equal(20.0D, baseline.maxHealth(), "baseline keeps max health");
        c.equal(150.0D, baseline.baseStatValues().get(ModifierKeys.DEFENSE), "baseline stores defense base");
        c.equal(0, baseline.statModifiers().size(), "baseline has no stat modifiers");
        c.equal(0, baseline.hitzonePercents().size(), "baseline hitzone map empty means default 100");
        c.equal(0, baseline.damageTakenModifiers().size(), "baseline has no damage modifiers");

        c.expectThrows(IllegalArgumentException.class, () -> {
            new DamageCalculationInput(Double.NaN, Map.of(), List.of(), Map.of(), List.of());
        }, "NaN maxHealth rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DamageCalculationInput(Double.POSITIVE_INFINITY, Map.of(), List.of(), Map.of(), List.of());
        }, "infinite maxHealth rejected");
        c.expectThrows(NullPointerException.class, () -> {
            new DamageCalculationInput(100.0D, null, List.of(), Map.of(), List.of());
        }, "null baseStatValues rejected");
        Map<ResourceLocation, Double> badBase = new LinkedHashMap<>();
        badBase.put(ModifierKeys.DEFENSE, Double.NaN);
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DamageCalculationInput(100.0D, badBase, List.of(), Map.of(), List.of());
        }, "non-finite base stat value rejected");
        c.expectThrows(NullPointerException.class, () -> {
            new DamageCalculationInput(100.0D, Map.of(), null, Map.of(), List.of());
        }, "null statModifiers rejected");
        List<ModifierEntry> badList = new ArrayList<>();
        badList.add(null);
        c.expectThrows(NullPointerException.class, () -> {
            new DamageCalculationInput(100.0D, Map.of(), List.of(), Map.of(), badList);
        }, "null damage modifier entry rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DamageCalculationInput(100.0D, Map.of(), List.of(), Map.of(DamageChannelRegistry.SLASH, -1), List.of());
        }, "hitzone below 0 rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DamageCalculationInput(100.0D, Map.of(), List.of(), Map.of(DamageChannelRegistry.SLASH, 101), List.of());
        }, "hitzone above 100 rejected");
        c.expectThrows(NullPointerException.class, () -> {
            new DamageCalculationInput(100.0D, Map.of(), List.of(), Map.of(), null);
        }, "null damageTakenModifiers rejected");

        DamagePacket packet = DamagePacket.of(null, null, List.of(slash(10.0F)), null);
        c.expectThrows(NullPointerException.class, () -> {
            DamageCalculator.calculate(null, baseline);
        }, "null packet rejected");
        c.expectThrows(NullPointerException.class, () -> {
            DamageCalculator.calculate(packet, null);
        }, "null input rejected");

        ChannelDamageResult validChannel = new ChannelDamageResult(DamageChannelRegistry.SLASH, 10.0D, 10.0D, 10.0D, 10.0D, 10);
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ChannelDamageResult(DamageChannelRegistry.SLASH, -1.0D, 1.0D, 1.0D, 1.0D, 1);
        }, "negative afterHitzone rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ChannelDamageResult(DamageChannelRegistry.SLASH, 1.0D, Double.NaN, 1.0D, 1.0D, 1);
        }, "NaN intermediate rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ChannelDamageResult(DamageChannelRegistry.SLASH, 1.0D, 1.0D, 1.0D, 1.0D, -1);
        }, "negative finalDamage rejected");
        c.expectThrows(NullPointerException.class, () -> {
            new ChannelDamageResult(null, 1.0D, 1.0D, 1.0D, 1.0D, 1);
        }, "null channel id in result rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DamageCalculationResult(List.of(), 0);
        }, "empty result rejected");
        List<ChannelDamageResult> nullChannelList = new ArrayList<>();
        nullChannelList.add(null);
        c.expectThrows(NullPointerException.class, () -> {
            new DamageCalculationResult(nullChannelList, 0);
        }, "null channel result rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DamageCalculationResult(List.of(validChannel), 99);
        }, "mismatched total rejected");
        DamageCalculationResult validResult = new DamageCalculationResult(List.of(validChannel), 10);
        c.equal(10, validResult.totalFinalDamage(), "valid result keeps total");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            validResult.channels().add(validChannel);
        }, "result channel list is immutable");
    }
}