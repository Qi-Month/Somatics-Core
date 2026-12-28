package top.matcha.somatics.api.shield;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.damage.AttackForm;
import top.matcha.somatics.api.damage.ChannelDamageResult;
import top.matcha.somatics.api.damage.DamageCalculationInput;
import top.matcha.somatics.api.damage.DamageCalculationResult;
import top.matcha.somatics.api.damage.DamageChannelEntry;
import top.matcha.somatics.api.damage.DamageChannelRegistry;
import top.matcha.somatics.api.damage.DamageFlag;
import top.matcha.somatics.api.damage.DamagePacket;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;
import top.matcha.somatics.api.modifier.ModifierOperation;
import top.matcha.somatics.common.shield.ShieldStore;

/**
 * 护盾肉质、耐久受击数值换算式、护盾事件类与到期记录自检（2026-12-28 主创裁定 A1/A2/A3/B1）.
 */
public final class ShieldDurabilityChecks {

    private static final ResourceLocation SOURCE = ResourceLocation.fromNamespaceAndPath("somatics_check", "dshield");
    private static final double TOLERANCE = 1.0E-6D;

    private ShieldDurabilityChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        hitzoneSpecRules(c);
        calculationRules(c);
        eventClassRules(c);
        expiryRules(c);
        return c.count();
    }

    private static ResourceLocation source(String name) {
        return ResourceLocation.fromNamespaceAndPath("somatics_check", "dshield_" + name);
    }

    private static Set<DamageFlag> flags(DamageFlag... flags) {
        EnumSet<DamageFlag> set = EnumSet.noneOf(DamageFlag.class);
        for (DamageFlag flag : flags) {
            set.add(flag);
        }
        return set;
    }

    private static DamageChannelEntry slash(float raw, DamageFlag... flags) {
        return new DamageChannelEntry(DamageChannelRegistry.SLASH, raw, DamageChannelRegistry.SLASH, null, flags(flags));
    }

    private static DamageChannelEntry fire(float raw, DamageFlag... flags) {
        return new DamageChannelEntry(DamageChannelRegistry.FIRE, raw, DamageChannelRegistry.FIRE, null, flags(flags));
    }

    private static Map<ResourceLocation, Integer> hitzones(Object... pairs) {
        Map<ResourceLocation, Integer> map = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            map.put((ResourceLocation) pairs[index], (Integer) pairs[index + 1]);
        }
        return map;
    }

    private static Map<ResourceLocation, Double> stats(Object... pairs) {
        Map<ResourceLocation, Double> map = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            map.put((ResourceLocation) pairs[index], (Double) pairs[index + 1]);
        }
        return map;
    }

    private static ShieldPositioner positioner(int boxes) {
        return (host, partialTick) -> {
            AABB[] result = new AABB[boxes];
            for (int index = 0; index < boxes; index++) {
                result[index] = new AABB(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
            }
            return result;
        };
    }

    private static DurabilityShieldSpec spec(String name, double maxDurability, Map<ResourceLocation, Integer> hitzones) {
        return new DurabilityShieldSpec(source(name), -1, maxDurability, 1, positioner(1), hitzones);
    }

    private static void near(CheckSupport c, double expected, double actual, String message) {
        c.check(Double.isFinite(actual) && Math.abs(expected - actual) <= TOLERANCE,
                message + ": expected " + expected + " but was " + actual);
    }

    private static void hitzoneSpecRules(CheckSupport c) {
        c.equal(100, DurabilityShieldSpec.DEFAULT_HITZONE, "shield default hitzone constant");
        c.equal(0, DurabilityShieldSpec.MIN_HITZONE, "shield min hitzone constant");
        c.equal(100, DurabilityShieldSpec.MAX_HITZONE, "shield max hitzone constant");

        Map<ResourceLocation, Integer> sourceMap = hitzones(DamageChannelRegistry.SLASH, 50,
                DamageChannelRegistry.FIRE, 0);
        DurabilityShieldSpec spec = spec("rules", 120.0D, sourceMap);
        c.equal(50, spec.hitzoneFor(DamageChannelRegistry.SLASH), "configured slash shield hitzone");
        c.equal(0, spec.hitzoneFor(DamageChannelRegistry.FIRE), "configured fire shield hitzone zero");
        c.equal(100, spec.hitzoneFor(DamageChannelRegistry.BLUNT), "unconfigured type default 100");
        c.equal(100, spec.hitzoneFor(null), "null damage type default 100");
        sourceMap.put(DamageChannelRegistry.SLASH, 1);
        c.equal(50, spec.hitzoneFor(DamageChannelRegistry.SLASH), "hitzone map defensively copied");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            spec.hitzones().put(DamageChannelRegistry.WATER, 30);
        }, "spec hitzone map immutable");

        DurabilityShieldSpec legacy = new DurabilityShieldSpec(source("legacy"), -1, 100.0D, 1, positioner(1));
        c.check(legacy.hitzones().isEmpty(), "legacy constructor defaults to empty hitzone map");
        c.equal(100, legacy.hitzoneFor(DamageChannelRegistry.SLASH), "legacy default hitzone 100");

        c.expectThrows(IllegalArgumentException.class, () -> {
            spec("negative", 100.0D, hitzones(DamageChannelRegistry.SLASH, -1));
        }, "negative shield hitzone rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            spec("too_big", 100.0D, hitzones(DamageChannelRegistry.SLASH, 101));
        }, "shield hitzone > 100 rejected");
        c.expectThrows(NullPointerException.class, () -> {
            new DurabilityShieldSpec(source("null_map"), -1, 100.0D, 1, positioner(1), null);
        }, "null hitzone map rejected");
        Map<ResourceLocation, Integer> nullValue = new LinkedHashMap<>();
        nullValue.put(DamageChannelRegistry.SLASH, null);
        c.expectThrows(NullPointerException.class, () -> {
            spec("null_value", 100.0D, nullValue);
        }, "null shield hitzone value rejected");
        Map<ResourceLocation, Integer> nullKey = new LinkedHashMap<>();
        nullKey.put(null, 50);
        c.expectThrows(NullPointerException.class, () -> {
            spec("null_key", 100.0D, nullKey);
        }, "null shield hitzone key rejected");
    }

    private static void calculationRules(CheckSupport c) {
        DamageCalculationInput hostInput = new DamageCalculationInput(1000.0D,
                stats(ModifierKeys.DEFENSE, 100.0D, DamageChannelRegistry.FIRE, -100.0D), List.of(),
                hitzones(DamageChannelRegistry.SLASH, 10), List.of());
        DurabilityShieldSpec spec = spec("calc", 180.5D, hitzones(DamageChannelRegistry.SLASH, 50,
                DamageChannelRegistry.FIRE, 100));
        DamagePacket packet = DamagePacket.of(null, null, List.of(slash(100.0F), fire(40.0F)), new Object());
        DamageCalculationResult result = ShieldResolver.calculateDurabilityDamage(packet, hostInput, spec);
        c.equal(105, result.totalFinalDamage(), "shield calculation: slash 25 + fire 80");
        c.equal(2, result.channels().size(), "shield calculation channel count");
        ChannelDamageResult slash = result.channels().get(0);
        ChannelDamageResult fire = result.channels().get(1);
        c.equal(DamageChannelRegistry.SLASH, slash.channelId(), "first channel slash");
        near(c, 50.0D, slash.afterHitzone(), "shield slash hitzone 50 not host 10");
        near(c, 25.0D, slash.afterDefense(), "shield slash after host defense 100");
        near(c, 25.0D, slash.afterModifiers(), "shield slash after modifiers");
        c.equal(25, slash.finalDamage(), "shield slash final 25");
        near(c, 40.0D, fire.afterHitzone(), "shield fire hitzone 100");
        near(c, 40.0D, fire.afterDefense(), "fire after defense unchanged");
        near(c, 80.0D, fire.afterResistance(), "shield fire after host resistance -100");
        c.equal(80, fire.finalDamage(), "shield fire final 80");

        DamageCalculationInput noDefenseInput = DamageCalculationInput.baseline(1000.0D, 0.0D);
        DurabilityShieldSpec zeroHitzone = spec("zero", 100.0D, hitzones(DamageChannelRegistry.SLASH, 0));
        DamageCalculationResult zero = ShieldResolver.calculateDurabilityDamage(
                DamagePacket.of(null, null, List.of(slash(100.0F)), new Object()), noDefenseInput, zeroHitzone);
        c.equal(0, zero.totalFinalDamage(), "shield hitzone 0 means zero durability damage");

        List<ModifierEntry> taken = List.of(new ModifierEntry(source("taken"), ModifierKeys.ALL_DAMAGE,
                ModifierOperation.FIXED, 5.0D, 0, -1));
        DamageCalculationInput modInput = new DamageCalculationInput(1000.0D,
                stats(ModifierKeys.DEFENSE, 0.0D), List.of(), Map.of(), taken);
        DamageCalculationResult modified = ShieldResolver.calculateDurabilityDamage(
                DamagePacket.of(null, null, List.of(slash(100.0F), fire(40.0F)), new Object()), modInput,
                spec("mod", 200.0D, hitzones(DamageChannelRegistry.SLASH, 50, DamageChannelRegistry.FIRE, 100)));
        c.equal(100, modified.totalFinalDamage(), "host taken modifiers apply to shield: 55 + 45");

        DamageCalculationResult fixed = ShieldResolver.calculateDurabilityDamage(
                DamagePacket.of(null, null, List.of(slash(50.0F, DamageFlag.FIXED)), new Object()), hostInput,
                zeroHitzone);
        c.equal(50, fixed.totalFinalDamage(), "FIXED skips shield hitzone/defense/resistance");

        DamageCalculationResult percent = ShieldResolver.calculateDurabilityDamage(
                DamagePacket.of(null, null, List.of(slash(10.0F, DamageFlag.PERCENT_MAX_HEALTH)), new Object()),
                new DamageCalculationInput(1000.0D, stats(ModifierKeys.DEFENSE, 100.0D), List.of(), Map.of(), List.of()),
                zeroHitzone);
        c.equal(100, percent.totalFinalDamage(), "PERCENT_MAX_HEALTH skips shield hitzone/defense/resistance");

        DamageCalculationResult ignoreDefense = ShieldResolver.calculateDurabilityDamage(
                DamagePacket.of(null, null, List.of(slash(100.0F, DamageFlag.IGNORE_DEFENSE), fire(40.0F,
                        DamageFlag.IGNORE_RESISTANCE)), new Object()), hostInput, spec("ignore", 200.0D,
                        hitzones(DamageChannelRegistry.SLASH, 50, DamageChannelRegistry.FIRE, 100)));
        c.equal(50, ignoreDefense.channels().get(0).finalDamage(), "IGNORE_DEFENSE on shield hit");
        c.equal(40, ignoreDefense.channels().get(1).finalDamage(), "IGNORE_RESISTANCE on shield hit");

        DamageCalculationResult rounding = ShieldResolver.calculateDurabilityDamage(
                DamagePacket.of(null, null, List.of(slash(45.0F)), new Object()), noDefenseInput,
                spec("round", 100.0D, hitzones(DamageChannelRegistry.SLASH, 50)));
        c.equal(23, rounding.totalFinalDamage(), "shield damage 22.5 rounds to 23");

        DurabilityShieldState low = new DurabilityShieldState(spec("apply", 50.0D, Map.of()), -1, 50.0D);
        DurabilityHitResult hit = ShieldResolver.applyDurabilityDamage(low, 105.0D);
        near(c, 50.0D, hit.damageApplied(), "applied capped at remaining shield durability");
        near(c, 55.0D, hit.overkill(), "shield overkill 55");
        near(c, 0.0D, hit.remainingDurability(), "shield remaining 0");
        c.check(hit.broken(), "shield broken on zero remaining");
    }

    private static void eventClassRules(CheckSupport c) {
        UUID targetId = new UUID(3L, 5L);
        DurabilityShieldSpec durability = spec("event", 120.0D, Map.of());
        ShieldCreatedEvent created = new ShieldCreatedEvent(targetId, null, durability);
        c.equal(targetId, created.getTargetId(), "created event target id");
        c.equal(null, created.getTarget(), "created event nullable target");
        c.equal(durability, created.getSpec(), "created event spec");
        c.equal(durability.sourceId(), created.getSourceId(), "created event source id");
        ImmunityShieldSpec immunity = new ImmunityShieldSpec(source("imm"), ShieldFilter.ALL, -1,
                ProjectileDisposition.KILL);
        ShieldCreatedEvent createdImm = new ShieldCreatedEvent(targetId, null, immunity);
        c.equal(immunity, createdImm.getSpec(), "created event supports immunity spec");
        ShieldExpiredEvent expired = new ShieldExpiredEvent(targetId, durability);
        c.equal(targetId, expired.getTargetId(), "expired event target id");
        c.equal(durability.sourceId(), expired.getSourceId(), "expired event source id");
        DurabilityHitResult result = new DurabilityHitResult(30.0D, 5.0D, 90.0D, false);
        ShieldHitEvent hit = new ShieldHitEvent(targetId, null, durability, 120.0D, result);
        c.equal(targetId, hit.getTargetId(), "hit event target id");
        c.equal(durability, hit.getSpec(), "hit event spec");
        c.equal(durability.sourceId(), hit.getSourceId(), "hit event source id");
        near(c, 120.0D, hit.getRemainingBefore(), "hit event remaining before");
        c.equal(result, hit.getHitResult(), "hit event result getter");
        DurabilityHitResult brokenResult = new DurabilityHitResult(50.0D, 55.0D, 0.0D, true);
        ShieldBrokenEvent broken = new ShieldBrokenEvent(targetId, null, durability, 50.0D, brokenResult);
        c.equal(brokenResult, broken.getHitResult(), "broken event result getter");
        c.check(broken.getHitResult().broken(), "broken event result is broken");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ShieldBrokenEvent(targetId, null, durability, 120.0D, result);
        }, "broken event rejects non-broken result");
        DamagePacket packet = DamagePacket.of(null, null, List.of(slash(10.0F)), new Object(), AttackForm.PROJECTILE,
                Set.of(source("arrow_or_bullet")));
        ShieldRicochetEvent ricochet = new ShieldRicochetEvent(targetId, null, immunity, packet,
                ProjectileDisposition.KILL);
        c.equal(targetId, ricochet.getTargetId(), "ricochet event target id");
        c.equal(immunity, ricochet.getSpec(), "ricochet event spec");
        c.equal(immunity.sourceId(), ricochet.getSourceId(), "ricochet event source id");
        c.equal(packet, ricochet.getPacket(), "ricochet event packet");
        c.equal(ProjectileDisposition.KILL, ricochet.getDisposition(), "ricochet event disposition");
    }

    private static void expiryRules(CheckSupport c) {
        ShieldStore store = new ShieldStore();
        UUID shortId = new UUID(10L, 1L);
        UUID permanentId = new UUID(10L, 2L);
        UUID twoTickId = new UUID(10L, 3L);
        ImmunityShieldSpec shortSpec = new ImmunityShieldSpec(source("short"), ShieldFilter.ALL, 1,
                ProjectileDisposition.KILL);
        ImmunityShieldSpec permanentSpec = new ImmunityShieldSpec(source("permanent"), ShieldFilter.ALL, -1,
                ProjectileDisposition.KILL);
        DurabilityShieldSpec twoTickSpec = new DurabilityShieldSpec(source("two"), 2, 100.0D, 1, positioner(1));
        store.add(shortId, shortSpec);
        store.add(permanentId, permanentSpec);
        store.add(twoTickId, twoTickSpec);
        List<ShieldStore.ExpiredShield> first = store.tick();
        c.equal(1, first.size(), "first tick expires duration 1 shield only");
        c.equal(shortId, first.get(0).targetId(), "expired record target id");
        c.equal(shortSpec, first.get(0).spec(), "expired record spec");
        c.check(!store.has(shortId), "duration 1 shield removed");
        c.check(store.has(permanentId), "permanent shield survives tick");
        c.check(store.has(twoTickId), "duration 2 shield survives first tick");
        List<ShieldStore.ExpiredShield> second = store.tick();
        c.equal(1, second.size(), "second tick expires duration 2 shield");
        c.equal(twoTickId, second.get(0).targetId(), "second expiry target id");
        c.equal(twoTickSpec, second.get(0).spec(), "second expiry spec");
        c.check(!store.has(twoTickId), "duration 2 shield removed after second tick");
        c.check(store.has(permanentId), "permanent shield still present");
        c.check(store.tick().isEmpty(), "permanent shield never expires");
    }
}