package top.matcha.somatics.common.stagger;

import java.util.List;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.damage.ImpactLevel;
import top.matcha.somatics.api.stagger.StaggerResolution;
import top.matcha.somatics.api.stagger.StaggerState;

/**
 * 硬直账本自检：多条目共存、优先级清除、同来源替换、独立倒计时与清理.
 */
public final class StaggerStoreChecks {

    private static final UUID TARGET = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-0000000000d2");
    private static final ResourceLocation PHYSICAL = ResourceLocation.fromNamespaceAndPath("somatics_core", "physical");
    private static final ResourceLocation ROAR = ResourceLocation.fromNamespaceAndPath("somatics_core", "roar");
    private static final ResourceLocation CUSTOM = ResourceLocation.fromNamespaceAndPath("somatics_check", "store_custom");
    private static final ResourceLocation DAMAGE = ResourceLocation.fromNamespaceAndPath("somatics_core", "damage");

    private StaggerStoreChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        initialAndOverwriteRules(c);
        priorityAndCoexistenceRules(c);
        sameSourceAndTieRules(c);
        tickRules(c);
        clearRules(c);
        return c.count();
    }

    private static ResourceLocation source(String name) {
        return ResourceLocation.fromNamespaceAndPath("somatics_check", "store_source_" + name);
    }

    private static StaggerResolution resolution(ResourceLocation type, int typePriority, ImpactLevel level,
                                                 int ticks, Vec3 knockback) {
        return new StaggerResolution(type, typePriority, level, ticks, ticks, knockback, 0, 0.0D, false, false, false);
    }

    private static void initialAndOverwriteRules(CheckSupport c) {
        StaggerStore store = new StaggerStore();
        c.check(!store.has(TARGET), "new store has no target");
        c.check(store.dominant(TARGET).isEmpty(), "empty store has no dominant");
        c.equal(List.of(), store.snapshot(TARGET), "empty snapshot is immutable empty list");
        c.check(store.submit(TARGET, DAMAGE, resolution(PHYSICAL, 0, ImpactLevel.INTERRUPT, 0, Vec3.ZERO)).isEmpty(),
                "non-hard-stagger resolution is not stored");
        c.check(!store.has(TARGET), "unsubmitted target stays absent");
        StaggerState first = store.submit(TARGET, DAMAGE, resolution(PHYSICAL, 0, ImpactLevel.STAGGER, 20,
                new Vec3(1.0D, 0.5D, 0.0D))).orElseThrow();
        c.equal(20, first.totalTicks(), "first entry keeps total ticks");
        c.equal(20, first.remainingTicks(), "first entry starts at total ticks");
        c.equal(new Vec3(1.0D, 0.5D, 0.0D), first.knockback(), "first entry keeps scaled knockback");
        c.check(store.has(TARGET), "submitted entry makes target staggered");
        c.equal(List.of(first), store.snapshot(TARGET), "single entry snapshot");
        StaggerState refreshed = store.submit(TARGET, DAMAGE, resolution(PHYSICAL, 0, ImpactLevel.SIT_DOWN, 8,
                Vec3.ZERO)).orElseThrow();
        c.equal(1, store.snapshot(TARGET).size(), "same source higher level replaces previous entry");
        c.equal(refreshed, store.dominant(TARGET).orElseThrow(), "new entry is dominant");
        c.equal(8, refreshed.totalTicks(), "replacement resets total ticks");
        c.equal(ImpactLevel.SIT_DOWN, refreshed.level(), "replacement updates level");
        store.submit(OTHER, source("other"), resolution(PHYSICAL, 0, ImpactLevel.INTERRUPT, 5, Vec3.ZERO));
        c.equal(1, store.snapshot(OTHER).size(), "other target is isolated");
        c.equal(2, store.trackedTargets().size(), "tracked target list contains both targets");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            store.snapshot(TARGET).clear();
        }, "store snapshot is immutable");
    }

    private static void priorityAndCoexistenceRules(CheckSupport c) {
        StaggerStore store = new StaggerStore();
        store.submit(TARGET, DAMAGE, resolution(PHYSICAL, 0, ImpactLevel.STAGGER, 20, Vec3.ZERO));
        store.submit(TARGET, source("roar"), resolution(ROAR, -1, ImpactLevel.LAUNCH, 10, Vec3.ZERO));
        List<StaggerState> both = store.snapshot(TARGET);
        c.equal(2, both.size(), "lower-priority special stagger coexists with higher physical stagger");
        c.equal(PHYSICAL, both.get(0).typeId(), "physical priority 0 outranks built-in special priority -1");
        c.equal(ROAR, both.get(1).typeId(), "special stagger stays active as lower priority entry");
        store.submit(TARGET, source("custom"), resolution(CUSTOM, 2, ImpactLevel.INTERRUPT, 12, Vec3.ZERO));
        List<StaggerState> afterCustom = store.snapshot(TARGET);
        c.equal(1, afterCustom.size(), "higher type priority clears all lower/equal active entries");
        c.equal(CUSTOM, afterCustom.get(0).typeId(), "custom type becomes sole dominant entry");
        store.submit(TARGET, DAMAGE, resolution(PHYSICAL, 0, ImpactLevel.LAUNCH, 15, Vec3.ZERO));
        List<StaggerState> afterLower = store.snapshot(TARGET);
        c.equal(2, afterLower.size(), "lower-priority impact is still recorded alongside higher dominant");
        c.equal(CUSTOM, afterLower.get(0).typeId(), "higher type priority remains dominant regardless of level");
        c.equal(PHYSICAL, afterLower.get(1).typeId(), "lower physical entry appears second");
        store.submit(TARGET, source("roar2"), resolution(ROAR, -1, ImpactLevel.KNOCKDOWN, 4, Vec3.ZERO));
        c.equal(3, store.snapshot(TARGET).size(), "lower priority entries can coexist under dominant");
        StaggerState dominant = store.dominant(TARGET).orElseThrow();
        c.equal(CUSTOM, dominant.typeId(), "dominant remains highest priority");
    }

    private static void sameSourceAndTieRules(CheckSupport c) {
        StaggerStore store = new StaggerStore();
        store.submit(TARGET, source("a"), resolution(PHYSICAL, 0, ImpactLevel.STAGGER, 10, Vec3.ZERO));
        store.submit(TARGET, source("a"), resolution(PHYSICAL, 0, ImpactLevel.INTERRUPT, 4, Vec3.ZERO));
        c.equal(1, store.snapshot(TARGET).size(), "same type/source reapply replaces old entry even at lower level");
        c.equal(ImpactLevel.INTERRUPT, store.dominant(TARGET).orElseThrow().level(), "same source replacement updates level");
        c.equal(4, store.dominant(TARGET).orElseThrow().remainingTicks(), "same source replacement resets remaining");
        StaggerStore tie = new StaggerStore();
        StaggerState older = tie.submit(TARGET, source("older"), resolution(PHYSICAL, 0, ImpactLevel.STAGGER, 10, Vec3.ZERO)).orElseThrow();
        StaggerState newer = tie.submit(TARGET, source("newer"), resolution(PHYSICAL, 0, ImpactLevel.STAGGER, 8, Vec3.ZERO)).orElseThrow();
        c.equal(1, tie.snapshot(TARGET).size(), "equal priority new impact replaces older different-source entry");
        c.equal(newer, tie.dominant(TARGET).orElseThrow(), "newer equal-priority entry is dominant");
        c.check(!older.equals(newer), "replaced equal-priority snapshot differs");
        StaggerStore higherType = new StaggerStore();
        higherType.submit(TARGET, source("one"), resolution(CUSTOM, 1, ImpactLevel.LAUNCH, 9, Vec3.ZERO));
        higherType.submit(TARGET, source("two"), resolution(CUSTOM, 1, ImpactLevel.INTERRUPT, 9, Vec3.ZERO));
        c.equal(2, higherType.snapshot(TARGET).size(), "same type priority compares level before replacement");
        c.equal(ImpactLevel.LAUNCH, higherType.dominant(TARGET).orElseThrow().level(), "higher level stays dominant");
        c.equal(ImpactLevel.INTERRUPT, higherType.snapshot(TARGET).get(1).level(), "lower same-type level added as secondary entry");
    }

    private static void tickRules(CheckSupport c) {
        StaggerStore exact = new StaggerStore();
        exact.submit(TARGET, source("custom"), resolution(CUSTOM, 2, ImpactLevel.INTERRUPT, 2, Vec3.ZERO));
        exact.submit(TARGET, DAMAGE, resolution(PHYSICAL, 0, ImpactLevel.STAGGER, 4, Vec3.ZERO));
        exact.submit(OTHER, DAMAGE, resolution(PHYSICAL, 0, ImpactLevel.INTERRUPT, 3, Vec3.ZERO));
        c.equal(List.of(), exact.tick(), "tick with no expiry reports no target change");
        c.equal(1, exact.dominant(TARGET).orElseThrow().remainingTicks(), "dominant countdown reaches one");
        c.equal(3, exact.snapshot(TARGET).get(1).remainingTicks(), "lower entry also decrements independently");
        c.equal(2, exact.snapshot(OTHER).get(0).remainingTicks(), "other target countdown decrements");
        List<UUID> changed = exact.tick();
        c.equal(List.of(TARGET), changed, "tick reports target whose entry expired");
        c.equal(1, exact.snapshot(TARGET).size(), "expired dominant removed while lower entry remains");
        c.equal(PHYSICAL, exact.dominant(TARGET).orElseThrow().typeId(), "lower entry becomes dominant after high expires");
        c.equal(2, exact.dominant(TARGET).orElseThrow().remainingTicks(), "surviving lower entry keeps its own remaining");
        c.equal(1, exact.snapshot(OTHER).get(0).remainingTicks(), "other target decreases again");
        c.equal(List.of(OTHER), exact.tick(), "other target expiry reported separately");
        c.equal(List.of(TARGET), exact.tick(), "final lower entry expiry reported");
        c.equal(List.of(), exact.tick(), "empty tick reports no changes");
        c.equal(List.of(), exact.trackedTargets(), "all expired entries remove targets");
        exact.clearAll();
        c.equal(0, exact.trackedTargets().size(), "clearAll empties store");
    }

    private static void clearRules(CheckSupport c) {
        StaggerStore store = new StaggerStore();
        store.submit(TARGET, DAMAGE, resolution(PHYSICAL, 0, ImpactLevel.STAGGER, 10, Vec3.ZERO));
        store.submit(TARGET, source("external"), resolution(CUSTOM, -1, ImpactLevel.INTERRUPT, 6, Vec3.ZERO));
        store.submit(OTHER, DAMAGE, resolution(PHYSICAL, 0, ImpactLevel.INTERRUPT, 5, Vec3.ZERO));
        c.equal(0, store.clearBySource(TARGET, source("missing")), "clearBySource missing source removes zero");
        c.equal(1, store.clearBySource(TARGET, source("external")), "clearBySource removes matching entries");
        c.equal(1, store.snapshot(TARGET).size(), "clearBySource keeps other sources");
        c.equal(PHYSICAL, store.dominant(TARGET).orElseThrow().typeId(), "remaining lower entry becomes dominant");
        c.equal(1, store.clearTarget(TARGET), "clearTarget returns actual removed entry count");
        c.equal(0, store.clearTarget(TARGET), "clearTarget missing target returns zero");
        c.equal(0, store.snapshot(TARGET).size(), "cleared target has empty snapshot");
        c.equal(1, store.snapshot(OTHER).size(), "clearTarget leaves other targets");
        c.equal(5, store.snapshot(OTHER).get(0).remainingTicks(), "unrelated target value is untouched by clears");
    }
}