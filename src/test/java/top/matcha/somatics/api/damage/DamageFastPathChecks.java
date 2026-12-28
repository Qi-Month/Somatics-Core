package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.modifier.ModifierChain;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;
import top.matcha.somatics.api.modifier.ModifierOperation;

/**
 * 受击数值性能优化的等价性自检：按键/按通道快速求值与原收集+排序链等价，
 * 以及物理3通道共用防御倍率、属性5通道共用同一路径时的数值与纯管线一致.
 */
public final class DamageFastPathChecks {

    private DamageFastPathChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        modifierEquivalence(c);
        physicalAndElementalPaths(c);
        pipelineMatchesCalculator(c);
        return c.count();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("somatics_core", path);
    }

    private static ModifierEntry mod(String source, ResourceLocation key, ModifierOperation op, double value, int priority) {
        return new ModifierEntry(id(source), key, op, value, priority, -1);
    }

    private static void modifierEquivalence(CheckSupport c) {
        List<ModifierEntry> statMods = new ArrayList<>();
        statMods.add(mod("d1", ModifierKeys.DEFENSE, ModifierOperation.FIXED, 10.0D, 2));
        statMods.add(mod("d2", ModifierKeys.DEFENSE, ModifierOperation.PERCENT, 20.0D, 1));
        statMods.add(mod("d3", ModifierKeys.DEFENSE, ModifierOperation.FIXED, 5.0D, 1));
        statMods.add(mod("f1", DamageChannelRegistry.FIRE, ModifierOperation.FIXED, 30.0D, 1));
        statMods.add(mod("f2", DamageChannelRegistry.FIRE, ModifierOperation.OVERRIDE, 10.0D, 0));
        statMods.add(mod("x1", id("unrelated"), ModifierOperation.FIXED, 999.0D, 0));
        List<ModifierEntry> defenseFiltered = new ArrayList<>();
        defenseFiltered.add(statMods.get(0));
        defenseFiltered.add(statMods.get(1));
        defenseFiltered.add(statMods.get(2));
        close(c, ModifierChain.apply(100.0D, defenseFiltered),
                ModifierChain.applyForKey(100.0D, statMods, ModifierKeys.DEFENSE),
                "applyForKey equals filtered apply for defense");
        List<ModifierEntry> fireFiltered = List.of(statMods.get(3), statMods.get(4));
        close(c, ModifierChain.apply(50.0D, fireFiltered),
                ModifierChain.applyForKey(50.0D, statMods, DamageChannelRegistry.FIRE),
                "applyForKey equals filtered apply for element");
        close(c, 50.0D, ModifierChain.applyForKey(50.0D, statMods, id("missing")),
                "applyForKey with no match returns initial");

        List<ModifierEntry> damageMods = new ArrayList<>();
        damageMods.add(mod("a1", ModifierKeys.ALL_DAMAGE, ModifierOperation.PERCENT, 10.0D, 2));
        damageMods.add(mod("p1", ModifierKeys.PHYSICAL_DAMAGE, ModifierOperation.FIXED, 4.0D, 1));
        damageMods.add(mod("s1", DamageChannelRegistry.SLASH, ModifierOperation.MULTIPLY, 2.0D, 0));
        damageMods.add(mod("fire1", DamageChannelRegistry.FIRE, ModifierOperation.FIXED, 7.0D, 1));
        damageMods.add(mod("unrelated", id("other_key"), ModifierOperation.FIXED, 999.0D, 0));
        List<ModifierEntry> slashMatched = ModifierChain.collectForChannel(damageMods, DamageChannelKind.PHYSICAL,
                DamageChannelRegistry.SLASH, null);
        close(c, ModifierChain.apply(100.0D, slashMatched),
                ModifierChain.applyForChannel(100.0D, damageMods, DamageChannelKind.PHYSICAL,
                        DamageChannelRegistry.SLASH, null),
                "applyForChannel equals collect+apply for slash");
        List<ModifierEntry> fireMatched = ModifierChain.collectForChannel(damageMods, DamageChannelKind.ELEMENTAL,
                DamageChannelRegistry.FIRE, DamageChannelRegistry.FIRE);
        close(c, ModifierChain.apply(100.0D, fireMatched),
                ModifierChain.applyForChannel(100.0D, damageMods, DamageChannelKind.ELEMENTAL,
                        DamageChannelRegistry.FIRE, DamageChannelRegistry.FIRE),
                "applyForChannel equals collect+apply for fire with duplicated key roles");
        close(c, 110.0D, ModifierChain.applyForChannel(100.0D, damageMods, DamageChannelKind.ELEMENTAL,
                DamageChannelRegistry.WATER, DamageChannelRegistry.WATER),
                "applyForChannel unaffected channel only gets all_damage modifier");
    }

    private static void close(CheckSupport c, double expected, double actual, String message) {
        c.check(Double.isFinite(actual) && Math.abs(expected - actual) <= 1.0E-9D,
                message + ": expected " + expected + " but was " + actual);
    }

    private static DamageChannelEntry entry(ResourceLocation channelId, float raw, ResourceLocation tag, DamageFlag... flags) {
        return new DamageChannelEntry(channelId, raw, tag, null, Set.of(flags));
    }

    private static void physicalAndElementalPaths(CheckSupport c) {
        Map<ResourceLocation, Integer> hitzones = new LinkedHashMap<>();
        hitzones.put(DamageChannelRegistry.SLASH, 60);
        hitzones.put(DamageChannelRegistry.BLUNT, 60);
        hitzones.put(DamageChannelRegistry.PROJECTILE, 60);
        DamageCalculationInput input = new DamageCalculationInput(1000.0D, Map.of(ModifierKeys.DEFENSE, 100.0D),
                List.of(), hitzones, List.of());
        for (ResourceLocation physical : List.of(DamageChannelRegistry.SLASH, DamageChannelRegistry.BLUNT,
                DamageChannelRegistry.PROJECTILE)) {
            DamagePacket packet = DamagePacket.of(null, null,
                    List.of(entry(physical, 40.0F, physical)), null);
            DamageCalculationResult result = DamageCalculator.calculate(packet, input);
            c.equal(12, result.channels().get(0).finalDamage(), "physical shared formula " + physical);
            close(c, 40.0D * 0.6D, result.channels().get(0).afterHitzone(), "physical hitzone " + physical);
            close(c, 12.0D, result.channels().get(0).afterDefense(), "physical defense " + physical);
        }
        ResourceLocation[] elements = {DamageChannelRegistry.FIRE, DamageChannelRegistry.WATER,
                DamageChannelRegistry.THUNDER, DamageChannelRegistry.ICE, DamageChannelRegistry.DRAGON};
        double[] resistances = {20.0D, -50.0D, 100.0D, -100.0D, 0.0D};
        for (int index = 0; index < elements.length; index++) {
            ResourceLocation element = elements[index];
            Map<ResourceLocation, Double> stats = new LinkedHashMap<>();
            stats.put(ModifierKeys.DEFENSE, 100.0D);
            stats.put(element, resistances[index]);
            Map<ResourceLocation, Integer> eleHitzones = new LinkedHashMap<>();
            eleHitzones.put(element, 50);
            DamageCalculationInput eleInput = new DamageCalculationInput(1000.0D, stats, List.of(), eleHitzones,
                    List.of());
            DamagePacket packet = DamagePacket.of(null, null, List.of(entry(element, 40.0F, element)), null);
            DamageCalculationResult result = DamageCalculator.calculate(packet, eleInput);
            double expected = 40.0D * 0.5D * Math.max(0.0D, Math.min(2.0D, (100.0D - resistances[index]) / 100.0D));
            int expectedFinal = expected <= 0.0D ? 0 : Math.max(1, (int) Math.floor(expected + 0.5D));
            c.equal(expectedFinal, result.channels().get(0).finalDamage(), "elemental shared formula " + element);
            close(c, 40.0D * 0.5D, result.channels().get(0).afterHitzone(), "elemental hitzone " + element);
            close(c, expected, result.channels().get(0).afterResistance(), "elemental resistance " + element);
        }
    }

    private static void pipelineMatchesCalculator(CheckSupport c) {
        Map<ResourceLocation, Double> stats = new LinkedHashMap<>();
        stats.put(ModifierKeys.DEFENSE, 50.0D);
        stats.put(DamageChannelRegistry.FIRE, 25.0D);
        stats.put(DamageChannelRegistry.THUNDER, -20.0D);
        List<ModifierEntry> statMods = List.of(
                mod("d", ModifierKeys.DEFENSE, ModifierOperation.PERCENT, 20.0D, 0),
                mod("f", DamageChannelRegistry.FIRE, ModifierOperation.FIXED, 15.0D, 0));
        List<ModifierEntry> damageMods = List.of(
                mod("all", ModifierKeys.ALL_DAMAGE, ModifierOperation.PERCENT, 10.0D, 1),
                mod("slash", DamageChannelRegistry.SLASH, ModifierOperation.FIXED, 3.0D, 0),
                mod("fire", DamageChannelRegistry.FIRE, ModifierOperation.MULTIPLY, 1.5D, 0),
                mod("elem", ModifierKeys.ELEMENTAL_DAMAGE, ModifierOperation.FIXED, 2.0D, 2));
        Map<ResourceLocation, Integer> hitzones = new LinkedHashMap<>();
        hitzones.put(DamageChannelRegistry.SLASH, 75);
        hitzones.put(DamageChannelRegistry.PROJECTILE, 40);
        hitzones.put(DamageChannelRegistry.FIRE, 60);
        hitzones.put(DamageChannelRegistry.THUNDER, 30);
        hitzones.put(DamageChannelRegistry.ICE, 0);
        DamageCalculationInput input = new DamageCalculationInput(500.0D, stats, statMods, hitzones, damageMods);
        List<DamageChannelEntry> combos = List.of(
                entry(DamageChannelRegistry.SLASH, 40.0F, DamageChannelRegistry.SLASH),
                entry(DamageChannelRegistry.FIRE, 20.0F, DamageChannelRegistry.FIRE),
                entry(DamageChannelRegistry.PROJECTILE, 33.0F, DamageChannelRegistry.PROJECTILE),
                entry(DamageChannelRegistry.THUNDER, 27.0F, DamageChannelRegistry.THUNDER),
                entry(DamageChannelRegistry.ICE, 50.0F, DamageChannelRegistry.ICE));
        for (int i = 0; i < combos.size(); i++) {
            DamageChannelEntry entry = combos.get(i);
            DamagePacket single = DamagePacket.of(null, null, List.of(entry), null);
            int expected = DamageCalculator.calculate(single, input).totalFinalDamage();
            HitReceipt receipt = DamageResolver.resolve(DamagePipelineRequest.body(single, UUID.randomUUID(), input));
            c.equal(expected, (int) Math.round(receipt.finalDamage()),
                    "pure pipeline matches calculator for channel " + entry.channelId());
        }
        // 1 物理 + 1 属性 是每 hit 的常见上限：同一 hit 内两条通道共享上下文缓存, 数值应与分别结算的和一致.
        DamagePacket slashOnly = DamagePacket.of(null, null, List.of(combos.get(0)), null);
        DamagePacket fireOnly = DamagePacket.of(null, null, List.of(combos.get(1)), null);
        DamagePacket mixed = DamagePacket.of(null, null, List.of(combos.get(0), combos.get(1)), null);
        int sum = DamageCalculator.calculate(slashOnly, input).totalFinalDamage()
                + DamageCalculator.calculate(fireOnly, input).totalFinalDamage();
        c.equal(sum, DamageCalculator.calculate(mixed, input).totalFinalDamage(),
                "mixed physical+elemental total equals sum of independent channels");
        HitReceipt mixedReceipt = DamageResolver.resolve(DamagePipelineRequest.body(mixed, UUID.randomUUID(), input));
        c.equal(sum, (int) Math.round(mixedReceipt.finalDamage()), "pure pipeline mixed total matches calculator sum");
        c.equal(2, mixedReceipt.channels().size(), "mixed receipt keeps both channels");
    }
}