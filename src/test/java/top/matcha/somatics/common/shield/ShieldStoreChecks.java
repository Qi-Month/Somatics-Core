package top.matcha.somatics.common.shield;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.shield.DurabilityHitResult;
import top.matcha.somatics.api.shield.DurabilityShieldSpec;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ImmunityShieldSpec;
import top.matcha.somatics.api.shield.ImmunityShieldState;
import top.matcha.somatics.api.shield.ProjectileDisposition;
import top.matcha.somatics.api.shield.ShieldFilter;
import top.matcha.somatics.api.shield.ShieldPositioner;
import top.matcha.somatics.api.shield.ShieldSpec;
import top.matcha.somatics.api.shield.ShieldState;
import top.matcha.somatics.api.shield.ShieldType;

/**
 * 护盾内存账本自检：单层约束, 来源移除, 耐久扣除与打碎, 到期语义与清理.
 */
public final class ShieldStoreChecks {

    private static final double TOLERANCE = 1.0E-9D;

    private ShieldStoreChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        singleShieldRules(c);
        durabilityRules(c);
        tickRules(c);
        validationRules(c);
        return c.count();
    }

    private static ResourceLocation source(String name) {
        return ResourceLocation.fromNamespaceAndPath("somatics_check", "store_" + name);
    }

    private static ShieldPositioner boxPositioner(int boxes) {
        return (host, partialTick) -> new AABB[boxes];
    }

    private static ImmunityShieldSpec immunity(String name, int duration) {
        return new ImmunityShieldSpec(source(name), ShieldFilter.ALL, duration, ProjectileDisposition.KILL);
    }

    private static DurabilityShieldSpec durability(String name, int duration, double maxDurability, int boxes) {
        return new DurabilityShieldSpec(source(name), duration, maxDurability, boxes, boxPositioner(boxes));
    }

    private static void near(CheckSupport c, double expected, double actual, String message) {
        c.check(Double.isFinite(actual) && Math.abs(expected - actual) <= TOLERANCE,
                message + ": expected " + expected + " but was " + actual);
    }

    private static void singleShieldRules(CheckSupport c) {
        ShieldStore store = new ShieldStore();
        UUID target = UUID.randomUUID();
        c.check(!store.has(target), "unknown target has no shield");
        c.check(store.get(target).isEmpty(), "unknown target snapshot is empty");
        c.check(store.getRemaining(target, source("imm")).isEmpty(), "unknown target remaining durability is empty");

        ShieldSpec immunity = immunity("imm", 40);
        store.add(target, immunity);
        c.check(store.has(target), "added shield is present");
        Optional<ShieldState> state = store.get(target);
        c.check(state.isPresent(), "added shield snapshot present");
        c.equal(ShieldType.IMMUNITY, state.get().type(), "stored shield keeps immunity type");
        c.equal(source("imm"), state.get().sourceId(), "stored shield keeps source id");
        c.equal(40, state.get().remainingTicks(), "stored shield starts with declared remaining ticks");
        c.check(state.get() instanceof ImmunityShieldState, "stored immunity shield is an ImmunityShieldState");
        c.check(store.getRemaining(target, source("imm")).isEmpty(), "immunity shield has no durability value");

        c.expectThrows(IllegalStateException.class, () -> {
            store.add(target, immunity("second", 10));
        }, "second shield on same target is rejected even with different source");
        c.expectThrows(IllegalStateException.class, () -> {
            store.add(target, durability("second_dur", 10, 50.0D, 1));
        }, "durability shield on target with immunity shield is rejected");
        c.equal(source("imm"), store.get(target).get().sourceId(), "rejected add keeps original shield intact");
        c.equal(40, store.get(target).get().remainingTicks(), "rejected add does not alter original remaining ticks");

        c.check(!store.remove(target, source("wrong")), "remove with wrong source returns false");
        c.check(store.has(target), "wrong-source removal keeps shield");
        c.check(store.remove(target, source("imm")), "remove with matching source returns true");
        c.check(!store.has(target), "removed shield is gone");
        c.check(store.get(target).isEmpty(), "removed shield snapshot empty");
        c.check(!store.remove(target, source("imm")), "removing absent shield returns false");

        store.add(target, durability("dur", -1, 80.0D, 2));
        c.check(store.has(target), "new shield may be added after removal");
        c.equal(ShieldType.DURABILITY, store.get(target).get().type(), "replacement shield has new type");
        c.check(store.clearTarget(target), "clearTarget removes any shield");
        c.check(!store.clearTarget(target), "clearTarget on empty target returns false");
        c.check(!store.has(target), "cleared target has no shield");

        UUID other = UUID.randomUUID();
        store.add(target, immunity("a", -1));
        store.add(other, immunity("b", -1));
        store.clearAll();
        c.check(!store.has(target) && !store.has(other), "clearAll removes every target shield");
    }

    private static void durabilityRules(CheckSupport c) {
        ShieldStore store = new ShieldStore();
        UUID target = UUID.randomUUID();
        store.add(target, durability("veil", -1, 100.0D, 2));
        c.check(store.has(target), "durability shield is stored");
        c.check(store.get(target).get() instanceof DurabilityShieldState, "stored shield snapshot is durability state");
        c.equal(100.0D, store.getRemaining(target, source("veil")).orElse(-1.0D), "initial remaining equals max durability");
        c.check(store.getRemaining(target, source("wrong")).isEmpty(), "remaining durability rejects wrong source");
        c.check(store.getRemaining(target, source("other")).isEmpty(), "remaining durability rejects unrelated source");

        Optional<DurabilityHitResult> first = store.damageDurability(target, 30.0D);
        c.check(first.isPresent(), "damage on durability shield returns a result");
        near(c, 30.0D, first.get().damageApplied(), "store result applies 30");
        near(c, 70.0D, first.get().remainingDurability(), "store leaves 70 durability");
        c.check(!first.get().broken(), "partial damage does not break shield");
        c.equal(70.0D, store.getRemaining(target, source("veil")).orElse(-1.0D), "store updates remaining durability to 70");
        c.check(store.has(target), "partially damaged shield remains present");
        DurabilityShieldState snapshot = (DurabilityShieldState) store.get(target).get();
        near(c, 70.0D, snapshot.remainingDurability(), "snapshot reports remaining durability 70");

        Optional<DurabilityHitResult> lethal = store.damageDurability(target, 100.0D);
        c.check(lethal.isPresent(), "lethal hit on durability shield returns a result");
        near(c, 70.0D, lethal.get().damageApplied(), "lethal hit applies remaining 70");
        near(c, 30.0D, lethal.get().overkill(), "lethal hit reports overkill 30");
        near(c, 0.0D, lethal.get().remainingDurability(), "lethal hit leaves zero durability");
        c.check(lethal.get().broken(), "lethal hit breaks shield");
        c.check(!store.has(target), "broken shield is removed immediately");
        c.check(store.get(target).isEmpty(), "broken shield snapshot empty");
        c.check(store.damageDurability(target, 5.0D).isEmpty(), "damage after break returns empty");
        c.check(store.getRemaining(target, source("veil")).isEmpty(), "remaining durability after break is empty");

        store.add(target, immunity("imm", -1));
        c.check(store.damageDurability(target, 10.0D).isEmpty(), "damageDurability ignores immunity shield");
        c.check(store.has(target), "immunity shield survives damageDurability call");
        c.check(store.getRemaining(target, source("imm")).isEmpty(), "immunity shield remaining durability stays empty");

        store.clearTarget(target);
        c.check(store.damageDurability(target, 10.0D).isEmpty(), "damageDurability on empty target returns empty");

        UUID veil = UUID.randomUUID();
        store.add(veil, durability("veil2", -1, 2.0D, 1));
        Optional<DurabilityHitResult> firstHit = store.damageDurability(veil, 0.75D);
        near(c, 1.25D, firstHit.get().remainingDurability(), "fractional store hit leaves 1.25 durability");
        Optional<DurabilityHitResult> secondHit = store.damageDurability(veil, 1.25D);
        c.check(secondHit.get().broken(), "second store hit breaks remaining 1.25 durability shield");
        c.check(!store.has(veil), "fractionally broken shield removed");
    }

    private static void tickRules(CheckSupport c) {
        ShieldStore store = new ShieldStore();
        UUID zero = UUID.randomUUID();
        UUID one = UUID.randomUUID();
        UUID two = UUID.randomUUID();
        UUID permanent = UUID.randomUUID();
        UUID durational = UUID.randomUUID();
        store.add(zero, immunity("zero", 0));
        store.add(one, immunity("one", 1));
        store.add(two, immunity("two", 2));
        store.add(permanent, immunity("permanent", -1));
        store.add(durational, durability("durational", 5, 90.0D, 1));

        store.tick();
        c.check(!store.has(zero), "duration 0 expired at first tick end");
        c.check(!store.has(one), "duration 1 expired at first tick end");
        c.check(store.has(two), "duration 2 survives first tick end");
        c.equal(1, store.get(two).get().remainingTicks(), "duration 2 decrements to 1 after first tick");
        c.check(store.has(permanent), "permanent shield survives tick");
        c.equal(-1, store.get(permanent).get().remainingTicks(), "permanent shield remaining ticks stays -1");
        c.check(store.has(durational), "duration 5 durability shield survives first tick");
        c.equal(4, store.get(durational).get().remainingTicks(), "durability shield remaining ticks decremented to 4");
        c.equal(90.0D, ((DurabilityShieldState) store.get(durational).get()).remainingDurability(),
                "tick does not change shield durability");

        store.tick();
        c.check(!store.has(two), "duration 2 expired at second tick end");
        c.check(store.has(permanent), "permanent shield still survives second tick");
        c.equal(3, store.get(durational).get().remainingTicks(), "durability shield decremented to 3 after second tick");
        store.tick();
        store.tick();
        c.check(store.has(durational), "duration 5 shield survives fourth tick end");
        c.equal(1, store.get(durational).get().remainingTicks(), "duration 5 shield has 1 tick left after fourth tick end");
        store.tick();
        c.check(!store.has(durational), "duration 5 shield expires at fifth tick end");

        UUID expired = UUID.randomUUID();
        store.add(expired, immunity("expired", 1));
        store.tick();
        c.check(!store.has(expired), "expired shield removed");
        store.add(expired, durability("readd", -1, 10.0D, 1));
        c.check(store.has(expired), "new shield can be added after expiry");
        c.equal(10.0D, store.getRemaining(expired, source("readd")).orElse(-1.0D), "new shield starts at full durability");

        UUID otherTarget = UUID.randomUUID();
        store.add(otherTarget, immunity("other", -1));
        store.clearTarget(permanent);
        c.check(!store.has(permanent) && store.has(otherTarget), "clearing one target keeps other target shield");
    }

    private static void validationRules(CheckSupport c) {
        ShieldStore store = new ShieldStore();
        UUID target = UUID.randomUUID();
        c.expectThrows(NullPointerException.class, () -> {
            store.add(null, immunity("null_target", -1));
        }, "store add rejects null target");
        c.expectThrows(NullPointerException.class, () -> {
            store.add(target, null);
        }, "store add rejects null spec");
        c.expectThrows(NullPointerException.class, () -> {
            store.has(null);
        }, "store has rejects null target");
        c.expectThrows(NullPointerException.class, () -> {
            store.remove(target, null);
        }, "store remove rejects null source");
        store.add(target, durability("valid", -1, 20.0D, 1));
        c.expectThrows(IllegalArgumentException.class, () -> {
            store.damageDurability(target, -1.0D);
        }, "store damage rejects negative damage");
        c.expectThrows(IllegalArgumentException.class, () -> {
            store.damageDurability(target, Double.NaN);
        }, "store damage rejects NaN damage");
        c.expectThrows(IllegalArgumentException.class, () -> {
            store.damageDurability(target, Double.POSITIVE_INFINITY);
        }, "store damage rejects infinite damage");
        c.equal(20.0D, store.getRemaining(target, source("valid")).orElse(-1.0D),
                "invalid damage leaves durability unchanged");
        c.check(store.has(target), "invalid damage leaves shield present");
        c.expectThrows(NullPointerException.class, () -> {
            store.getRemaining(target, null);
        }, "store getRemaining rejects null source");
        c.expectThrows(NullPointerException.class, () -> {
            store.clearTarget(null);
        }, "store clearTarget rejects null target");
        OptionalDouble remaining = store.getRemaining(target, source("valid"));
        c.check(remaining.isPresent(), "valid remaining durability query returns present OptionalDouble");
        c.expectThrows(NullPointerException.class, () -> {
            store.get(null);
        }, "store get rejects null target");
        c.expectThrows(NullPointerException.class, () -> {
            store.damageDurability(null, 1.0D);
        }, "store damage rejects null target");
    }
}