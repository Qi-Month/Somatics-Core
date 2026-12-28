package top.matcha.somatics.common.state;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.CheckSupport;

/**
 * 实体状态内存账本自检：唯一加入、刷新保序、移除重排、读档替换、版本化 tick 与重入跳过规则.
 */
public final class EntityStateStoreChecks {

    private static final UUID TARGET_A = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID TARGET_B = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

    private EntityStateStoreChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        addAndQueryRules(c);
        refreshAndOrderRules(c);
        removeAndClearRules(c);
        validationRules(c);
        restoreRules(c);
        tickSemantics(c);
        reentrancyRules(c);
        return c.count();
    }

    private static ResourceLocation state(String name) {
        return ResourceLocation.fromNamespaceAndPath("somatics_check", "state_" + name);
    }

    private static void addAndQueryRules(CheckSupport c) {
        EntityStateStore store = new EntityStateStore();
        c.equal(0, store.snapshot(TARGET_A).size(), "new store has no states");
        c.equal(0, store.snapshotAll().size(), "new store has no targets");
        c.equal(0, store.snapshotForTick().size(), "new store tick snapshot is empty");
        c.check(!store.contains(TARGET_A, state("missing")), "missing state is not contained");
        c.equal(OptionalInt.empty(), store.getRemaining(TARGET_A, state("missing")), "missing state has no remaining ticks");
        c.check(store.putNew(TARGET_A, state("first"), 20), "putNew inserts new state");
        c.check(store.putNew(TARGET_A, state("permanent"), -1), "putNew accepts permanent state");
        c.check(store.putNew(TARGET_B, state("other"), 0), "putNew accepts zero-duration state");
        c.check(store.contains(TARGET_A, state("first")), "contains reports inserted state");
        c.equal(OptionalInt.of(20), store.getRemaining(TARGET_A, state("first")), "remaining ticks stored");
        c.equal(OptionalInt.of(-1), store.getRemaining(TARGET_A, state("permanent")), "permanent state stores -1");
        c.equal(20, store.snapshot(TARGET_A).get(state("first")), "snapshot exposes remaining value");
        c.equal(List.of(state("first"), state("permanent")), new ArrayList<>(store.snapshot(TARGET_A).keySet()), "snapshot preserves first-add order");
        c.equal(0, store.snapshot(TARGET_B).get(state("other")), "zero-duration state is active before tick");
        c.equal(3, store.snapshotAll().values().stream().mapToInt(Map::size).sum(), "snapshotAll covers all targets");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            store.snapshot(TARGET_A).put(state("injected"), 1);
        }, "state snapshot is immutable");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            store.snapshotAll().remove(TARGET_A);
        }, "all-target snapshot is immutable");
        c.check(!store.putNew(TARGET_A, state("first"), 99), "putNew on existing state returns false");
        c.equal(OptionalInt.of(20), store.getRemaining(TARGET_A, state("first")), "failed putNew keeps original duration");
    }

    private static void refreshAndOrderRules(CheckSupport c) {
        EntityStateStore store = new EntityStateStore();
        store.putNew(TARGET_A, state("z_first"), 10);
        store.putNew(TARGET_A, state("a_second"), -1);
        store.putNew(TARGET_A, state("m_third"), 3);
        c.check(!store.refresh(TARGET_A, state("missing"), 5), "refresh of missing state returns false");
        c.check(store.refresh(TARGET_A, state("z_first"), -1), "refresh existing state returns true");
        c.equal(OptionalInt.of(-1), store.getRemaining(TARGET_A, state("z_first")), "refresh updates remaining duration");
        c.equal(List.of(state("z_first"), state("a_second"), state("m_third")), new ArrayList<>(store.snapshot(TARGET_A).keySet()), "refresh keeps original position");
        store.refresh(TARGET_A, state("a_second"), 4);
        c.equal(List.of(state("z_first"), state("a_second"), state("m_third")), new ArrayList<>(store.snapshot(TARGET_A).keySet()), "repeated refresh still keeps position");
        c.equal(OptionalInt.of(4), store.getRemaining(TARGET_A, state("a_second")), "refresh permanent state to timed state");
        c.equal(0, store.snapshot(TARGET_B).size(), "other target remains isolated");
    }

    private static void removeAndClearRules(CheckSupport c) {
        EntityStateStore store = new EntityStateStore();
        store.putNew(TARGET_A, state("first"), 5);
        store.putNew(TARGET_A, state("second"), 5);
        store.putNew(TARGET_B, state("first"), 5);
        c.check(!store.remove(TARGET_A, state("missing")), "removing missing state returns false");
        c.check(store.remove(TARGET_A, state("first")), "removing existing state returns true");
        c.equal(List.of(state("second")), new ArrayList<>(store.snapshot(TARGET_A).keySet()), "only removed state disappears");
        c.equal(1, store.snapshot(TARGET_B).size(), "other target unaffected by removal");
        store.putNew(TARGET_A, state("first"), 7);
        c.equal(List.of(state("second"), state("first")), new ArrayList<>(store.snapshot(TARGET_A).keySet()), "state re-added after exit moves to end");
        c.equal(2, store.clearTarget(TARGET_A), "clearTarget returns removed count");
        c.equal(0, store.snapshot(TARGET_A).size(), "clearTarget removes all states of target");
        c.equal(0, store.clearTarget(TARGET_A), "clearTarget on empty target returns zero");
        c.equal(1, store.snapshot(TARGET_B).size(), "clearTarget keeps other target");
        c.equal(1, store.clearTarget(TARGET_B), "clearTarget handles permanent state");
        store.putNew(TARGET_A, state("a"), 1);
        store.putNew(TARGET_B, state("b"), 2);
        store.clearAll();
        c.equal(0, store.snapshotAll().size(), "clearAll removes every target and state");
    }

    private static void validationRules(CheckSupport c) {
        EntityStateStore store = new EntityStateStore();
        c.expectThrows(NullPointerException.class, () -> store.putNew(null, state("x"), 1), "null target rejected");
        c.expectThrows(NullPointerException.class, () -> store.putNew(TARGET_A, null, 1), "null state id rejected");
        c.expectThrows(IllegalArgumentException.class, () -> store.putNew(TARGET_A, state("x"), -2), "duration below -1 rejected on insert");
        c.expectThrows(NullPointerException.class, () -> store.getRemaining(null, state("x")), "null target rejected on query");
        c.expectThrows(NullPointerException.class, () -> store.contains(TARGET_A, null), "null state id rejected on contains");
        c.expectThrows(NullPointerException.class, () -> store.snapshot(null), "null target rejected on snapshot");
        c.expectThrows(NullPointerException.class, () -> store.remove(null, state("x")), "null target rejected on remove");
        store.putNew(TARGET_A, state("valid"), 1);
        c.expectThrows(IllegalArgumentException.class, () -> store.refresh(TARGET_A, state("valid"), -2), "invalid refresh rejected and leaves state unchanged");
        c.equal(OptionalInt.of(1), store.getRemaining(TARGET_A, state("valid")), "invalid refresh did not modify stored value");
        c.expectThrows(IllegalArgumentException.class, () -> store.replaceTarget(TARGET_A, Map.of(state("x"), -2)), "invalid replace rejected");
        c.equal(OptionalInt.of(1), store.getRemaining(TARGET_A, state("valid")), "invalid replace leaves previous target intact");
        c.expectThrows(NullPointerException.class, () -> store.replaceTarget(TARGET_A, null), "null replace map rejected");
        c.expectThrows(NullPointerException.class, () -> store.isUnchanged(TARGET_A, null, 1L), "null state id rejected on revision query");
        c.check(!store.isUnchanged(TARGET_A, state("missing"), 1L), "missing entry is never unchanged");
        c.expectThrows(IllegalArgumentException.class, () -> new EntityStateStore.StateEntry(state("x"), -2, 1L), "tick snapshot entry rejects invalid remaining value");
    }

    private static void restoreRules(CheckSupport c) {
        EntityStateStore store = new EntityStateStore();
        store.putNew(TARGET_A, state("old"), 9);
        LinkedHashMap<ResourceLocation, Integer> restored = new LinkedHashMap<>();
        restored.put(state("z"), 7);
        restored.put(state("a"), -1);
        restored.put(state("zero"), 0);
        store.replaceTarget(TARGET_A, restored);
        c.equal(List.of(state("z"), state("a"), state("zero")), new ArrayList<>(store.snapshot(TARGET_A).keySet()), "replaceTarget installs saved order and drops old states");
        c.equal(OptionalInt.of(7), store.getRemaining(TARGET_A, state("z")), "restored timed state keeps remaining ticks");
        c.equal(OptionalInt.of(-1), store.getRemaining(TARGET_A, state("a")), "restored permanent state keeps -1");
        c.equal(OptionalInt.empty(), store.getRemaining(TARGET_A, state("old")), "old runtime-only state is gone after restore");
        restored.put(state("z"), 99);
        c.equal(OptionalInt.of(7), store.getRemaining(TARGET_A, state("z")), "replacement copies input map");
        store.replaceTarget(TARGET_A, Map.of());
        c.equal(0, store.snapshot(TARGET_A).size(), "empty replacement clears target");
        c.equal(0, store.snapshotForTick().size(), "empty replacement removes target from tick snapshot");
    }

    private static List<ResourceLocation> advanceOneTick(EntityStateStore store) {
        List<ResourceLocation> expired = new ArrayList<>();
        for (EntityStateStore.TickTarget target : store.snapshotForTick()) {
            for (EntityStateStore.StateEntry candidate : target.entries()) {
                ResourceLocation id = candidate.stateId();
                if (!store.isUnchanged(target.targetId(), id, candidate.revision())) {
                    continue;
                }
                int remaining = candidate.remainingTicks();
                if (remaining < 0) {
                    continue;
                }
                if (remaining <= 1) {
                    if (store.expireIfUnchanged(target.targetId(), id, candidate.revision())) {
                        expired.add(id);
                    }
                } else {
                    store.decrementIfUnchanged(target.targetId(), id, candidate.revision());
                }
            }
        }
        return expired;
    }

    private static void tickSemantics(CheckSupport c) {
        EntityStateStore store = new EntityStateStore();
        store.putNew(TARGET_A, state("permanent"), -1);
        store.putNew(TARGET_A, state("zero"), 0);
        store.putNew(TARGET_A, state("one"), 1);
        store.putNew(TARGET_A, state("two"), 2);
        store.putNew(TARGET_A, state("three"), 3);
        store.putNew(TARGET_B, state("other_two"), 2);
        List<EntityStateStore.TickTarget> view = store.snapshotForTick();
        c.equal(List.of(TARGET_A, TARGET_B), List.of(view.get(0).targetId(), view.get(1).targetId()), "tick snapshot preserves target order");
        c.equal(List.of(state("permanent"), state("zero"), state("one"), state("two"), state("three")), view.get(0).entries().stream().map(EntityStateStore.StateEntry::stateId).toList(), "tick snapshot preserves state order with current remaining values");
        c.equal(List.of(-1, 0, 1, 2, 3), view.get(0).entries().stream().map(EntityStateStore.StateEntry::remainingTicks).toList(), "tick snapshot exposes pre-decrement remaining ticks");
        c.equal(OptionalInt.of(-1), store.getRemaining(TARGET_A, state("permanent")), "permanent remaining is -1");

        List<ResourceLocation> expired = advanceOneTick(store);
        c.equal(List.of(state("zero"), state("one")), expired, "zero/one states expire at first tick end");
        c.equal(List.of(state("permanent"), state("two"), state("three")), new ArrayList<>(store.snapshot(TARGET_A).keySet()), "only surviving states remain after first tick");
        c.equal(1, store.snapshot(TARGET_A).get(state("two")), "two-tick state has one tick left");
        c.equal(2, store.snapshot(TARGET_A).get(state("three")), "three-tick state has two ticks left");
        c.equal(1, store.snapshot(TARGET_B).get(state("other_two")), "two-tick state on another target has one tick left after first tick");
        c.equal(OptionalInt.of(-1), store.getRemaining(TARGET_A, state("permanent")), "permanent state not decremented");

        expired = advanceOneTick(store);
        c.equal(List.of(state("two"), state("other_two")), expired, "two-tick states expire at second tick end");
        c.equal(0, store.snapshot(TARGET_B).size(), "expired target entry disappears");
        c.equal(1, store.snapshot(TARGET_A).get(state("three")), "three-tick state has one tick left after two ticks");
        expired = advanceOneTick(store);
        c.equal(List.of(state("three")), expired, "three-tick state expires at third tick end");
        c.equal(List.of(state("permanent")), new ArrayList<>(store.snapshot(TARGET_A).keySet()), "permanent state survives all timed states");
        expired = advanceOneTick(store);
        c.check(expired.isEmpty(), "permanent state never expires");
        c.equal(OptionalInt.of(-1), store.getRemaining(TARGET_A, state("permanent")), "permanent state still active after further ticks");

        store.putNew(TARGET_A, state("two"), 2);
        expired = advanceOneTick(store);
        c.equal(1, store.snapshot(TARGET_A).get(state("two")), "re-added timed state starts at full duration");
        store.refresh(TARGET_A, state("two"), 5);
        expired = advanceOneTick(store);
        c.equal(4, store.snapshot(TARGET_A).get(state("two")), "refreshed state continues countdown from new duration");
    }

    private static void reentrancyRules(CheckSupport c) {
        EntityStateStore store = new EntityStateStore();
        store.putNew(TARGET_A, state("decrement"), 2);
        store.putNew(TARGET_A, state("refresh"), 2);
        store.putNew(TARGET_A, state("remove"), 1);
        store.putNew(TARGET_A, state("expire"), 1);
        List<EntityStateStore.TickTarget> view = store.snapshotForTick();
        c.equal(4, view.size() == 1 ? view.get(0).entries().size() : -1, "one target snapshot has four candidates");
        Map<ResourceLocation, Long> revisions = new LinkedHashMap<>();
        for (EntityStateStore.StateEntry entry : view.get(0).entries()) {
            revisions.put(entry.stateId(), entry.revision());
            c.check(store.isUnchanged(TARGET_A, entry.stateId(), entry.revision()), "fresh candidate matches current revision");
        }

        long decrementRevision = revisions.get(state("decrement"));
        c.check(store.decrementIfUnchanged(TARGET_A, state("decrement"), decrementRevision), "unchanged timed state decrements once");
        c.equal(1, store.snapshot(TARGET_A).get(state("decrement")), "decrement reduced remaining by one");
        c.check(!store.isUnchanged(TARGET_A, state("decrement"), decrementRevision), "decrement advances revision");
        c.check(!store.decrementIfUnchanged(TARGET_A, state("decrement"), decrementRevision), "stale revision cannot decrement twice in one round");
        c.equal(1, store.snapshot(TARGET_A).get(state("decrement")), "second stale decrement had no effect");
        long currentDecrementRevision = store.snapshotForTick().get(0).entries().get(0).revision();
        c.check(!store.expireIfUnchanged(TARGET_A, state("decrement"), currentDecrementRevision + 999L), "wrong revision cannot expire state");

        long refreshRevision = revisions.get(state("refresh"));
        store.refresh(TARGET_A, state("refresh"), 9);
        c.check(!store.isUnchanged(TARGET_A, state("refresh"), refreshRevision), "refresh advances revision");
        c.check(!store.decrementIfUnchanged(TARGET_A, state("refresh"), refreshRevision), "state refreshed during tick is not decremented by stale candidate");
        c.equal(9, store.snapshot(TARGET_A).get(state("refresh")), "refreshed duration survives current tick");

        long removeRevision = revisions.get(state("remove"));
        c.check(store.remove(TARGET_A, state("remove")), "listener may remove state during tick round");
        c.check(!store.isUnchanged(TARGET_A, state("remove"), removeRevision), "removed state no longer matches candidate revision");
        c.check(!store.expireIfUnchanged(TARGET_A, state("remove"), removeRevision), "removed state is not expired a second time");

        long expireRevision = revisions.get(state("expire"));
        store.refresh(TARGET_A, state("expire"), 1);
        c.check(!store.expireIfUnchanged(TARGET_A, state("expire"), expireRevision), "refreshed expiring state is not expired by stale candidate");
        c.equal(1, store.snapshot(TARGET_A).get(state("expire")), "refreshed expiring state remains active");

        EntityStateStore fresh = new EntityStateStore();
        fresh.putNew(TARGET_A, state("one"), 1);
        fresh.putNew(TARGET_A, state("two"), 2);
        EntityStateStore.StateEntry twoEntry = fresh.snapshotForTick().get(0).entries().get(1);
        c.check(!fresh.expireIfUnchanged(TARGET_A, state("two"), twoEntry.revision()), "state with remaining 2 cannot expire early");
        c.check(!fresh.decrementIfUnchanged(TARGET_A, state("one"), fresh.snapshotForTick().get(0).entries().get(0).revision()), "state with remaining 1 cannot be decremented to zero");
        EntityStateStore.StateEntry oneEntry = fresh.snapshotForTick().get(0).entries().get(0);
        c.check(fresh.expireIfUnchanged(TARGET_A, state("one"), oneEntry.revision()), "state with remaining 1 expires as already at expiry boundary");
        c.equal(OptionalInt.empty(), fresh.getRemaining(TARGET_A, state("one")), "expired state removed from ledger");

        EntityStateStore addedDuringTick = new EntityStateStore();
        addedDuringTick.putNew(TARGET_A, state("old"), -1);
        List<EntityStateStore.TickTarget> round = addedDuringTick.snapshotForTick();
        addedDuringTick.putNew(TARGET_A, state("new"), 2);
        c.equal(1, round.get(0).entries().size(), "state added during tick is absent from this round snapshot");
        List<EntityStateStore.TickTarget> nextRound = addedDuringTick.snapshotForTick();
        c.equal(List.of(state("old"), state("new")), nextRound.get(0).entries().stream().map(EntityStateStore.StateEntry::stateId).toList(), "state added during tick appears in next tick snapshot");
        c.check(!addedDuringTick.decrementIfUnchanged(TARGET_A, state("new"), round.get(0).entries().get(0).revision()), "unseen newly added state is untouched by previous round");
        c.equal(2, addedDuringTick.snapshot(TARGET_A).get(state("new")), "new state retains full duration until next tick");
    }
}