package top.matcha.somatics.common.modifier;

import java.util.List;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.damage.DamageChannelKind;
import top.matcha.somatics.api.damage.DamageChannelRegistry;
import top.matcha.somatics.api.modifier.ModifierChain;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;
import top.matcha.somatics.api.modifier.ModifierOperation;

/**
 * 修正器内存账本自检：唯一键覆盖, 注册顺序保持, 优先级稳定的链顺序, 到期计时与清理.
 */
public final class ModifierStoreChecks {

    private static final UUID TARGET_A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID TARGET_B = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    private ModifierStoreChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        addAndQueryRules(c);
        overwriteRules(c);
        removeAndClearRules(c);
        durationRules(c);
        orderingRules(c);
        return c.count();
    }

    private static ResourceLocation source(String name) {
        return ResourceLocation.fromNamespaceAndPath("somatics_check", "source_" + name);
    }

    private static ModifierEntry entry(String sourceName, ResourceLocation key, ModifierOperation operation,
                                       double value, int priority, int durationTicks) {
        return new ModifierEntry(source(sourceName), key, operation, value, priority, durationTicks);
    }

    private static void addAndQueryRules(CheckSupport c) {
        ModifierStore store = new ModifierStore();
        c.equal(0, store.getModifiers(TARGET_A).size(), "new store has no modifiers");
        ModifierEntry fixed = entry("a", ModifierKeys.DEFENSE, ModifierOperation.FIXED, 25.0D, 0, 20);
        c.check(!store.add(TARGET_A, fixed), "adding new modifier returns false");
        List<ModifierEntry> defense = store.getModifiers(TARGET_A, ModifierKeys.DEFENSE);
        c.equal(1, defense.size(), "modifier stored under target and key");
        c.equal(fixed, defense.get(0), "stored snapshot equals added modifier");
        c.equal(1, store.getModifiers(TARGET_A).size(), "all-modifier query returns the record");
        c.equal(0, store.getModifiers(TARGET_B).size(), "other target is isolated");
        c.equal(0, store.getModifiers(TARGET_A, DamageChannelRegistry.FIRE).size(), "other key is isolated");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            defense.add(fixed);
        }, "returned modifier list is immutable");
        c.expectThrows(NullPointerException.class, () -> {
            store.add(null, fixed);
        }, "null target rejected");
        c.expectThrows(NullPointerException.class, () -> {
            store.add(TARGET_A, null);
        }, "null modifier rejected");
        c.expectThrows(NullPointerException.class, () -> {
            store.getModifiers(null);
        }, "null target query rejected");
        c.expectThrows(NullPointerException.class, () -> {
            store.getModifiers(TARGET_A, null);
        }, "null key query rejected");
    }

    private static void overwriteRules(CheckSupport c) {
        ModifierStore store = new ModifierStore();
        ModifierEntry first = entry("same", ModifierKeys.DEFENSE, ModifierOperation.FIXED, 25.0D, 0, 20);
        ModifierEntry second = entry("same", ModifierKeys.DEFENSE, ModifierOperation.PERCENT, 50.0D, 3, 5);
        store.add(TARGET_A, first);
        c.check(store.add(TARGET_A, second), "adding same target/key/source overwrites and returns true");
        List<ModifierEntry> after = store.getModifiers(TARGET_A, ModifierKeys.DEFENSE);
        c.equal(1, after.size(), "overwrite keeps exactly one record");
        c.equal(ModifierOperation.PERCENT, after.get(0).operation(), "overwrite updates operation");
        c.equal(50.0D, after.get(0).value(), "overwrite updates value");
        c.equal(3, after.get(0).priority(), "overwrite updates priority");
        c.equal(5, after.get(0).durationTicks(), "overwrite resets duration");
        store.add(TARGET_A, entry("same_other_key", ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, 2.0D, 0, -1));
        store.add(TARGET_A, entry("distinct_source", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 4.0D, 0, -1));
        ModifierEntry refreshed = entry("same_other_key", ModifierKeys.ALL_DAMAGE, ModifierOperation.PERCENT, 10.0D, 2, -1);
        c.check(store.add(TARGET_A, refreshed), "overwrite across another key with same source works");
        List<ModifierEntry> all = store.getModifiers(TARGET_A);
        c.equal(3, all.size(), "three distinct (key, source) records exist");
        c.equal(refreshed, all.get(1), "overwrite keeps original registration position");
        c.equal(source("distinct_source"), all.get(2).sourceId(), "later distinct source stays after refreshed record");
    }

    private static void removeAndClearRules(CheckSupport c) {
        ModifierStore store = new ModifierStore();
        store.add(TARGET_A, entry("one", ModifierKeys.DEFENSE, ModifierOperation.FIXED, 1.0D, 0, -1));
        store.add(TARGET_A, entry("two", ModifierKeys.DEFENSE, ModifierOperation.FIXED, 2.0D, 0, -1));
        store.add(TARGET_B, entry("one", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 3.0D, 0, -1));
        c.check(!store.remove(TARGET_A, ModifierKeys.DEFENSE, source("missing")), "removing unknown source returns false");
        c.check(store.remove(TARGET_A, ModifierKeys.DEFENSE, source("one")), "removing existing source returns true");
        c.equal(1, store.getModifiers(TARGET_A, ModifierKeys.DEFENSE).size(), "only the removed source disappears");
        c.equal(source("two"), store.getModifiers(TARGET_A, ModifierKeys.DEFENSE).get(0).sourceId(), "other source remains");
        c.check(!store.remove(TARGET_A, ModifierKeys.DEFENSE, source("one")), "second removal returns false");
        c.equal(1, store.getModifiers(TARGET_B).size(), "other target unaffected by removal");
        store.clearTarget(TARGET_A);
        c.equal(0, store.getModifiers(TARGET_A).size(), "clearTarget removes target modifiers");
        c.equal(1, store.getModifiers(TARGET_B).size(), "clearTarget keeps other targets");
        store.clearAll();
        c.equal(0, store.getModifiers(TARGET_B).size(), "clearAll removes every target");
    }

    private static void durationRules(CheckSupport c) {
        ModifierStore store = new ModifierStore();
        store.add(TARGET_A, entry("permanent", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 1.0D, 0, -1));
        store.add(TARGET_A, entry("zero", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 2.0D, 0, 0));
        store.add(TARGET_A, entry("one", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 3.0D, 0, 1));
        store.add(TARGET_A, entry("two", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 4.0D, 0, 2));
        store.add(TARGET_A, entry("twenty", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 5.0D, 0, 20));
        c.equal(5, store.getModifiers(TARGET_A).size(), "all five modifiers active before first tick end");

        store.tick();
        List<ModifierEntry> afterOne = store.getModifiers(TARGET_A);
        c.equal(3, afterOne.size(), "after first tick end zero/one-tick modifiers expired");
        c.equal(-1, afterOne.get(0).durationTicks(), "permanent modifier keeps negative duration");
        c.equal(1, afterOne.get(1).durationTicks(), "two-tick modifier has one tick left after first tick");
        c.equal(19, afterOne.get(2).durationTicks(), "twenty-tick modifier has 19 ticks left after first tick");

        store.tick();
        List<ModifierEntry> afterTwo = store.getModifiers(TARGET_A);
        c.equal(2, afterTwo.size(), "two-tick modifier expires at end of second tick");
        c.equal(18, afterTwo.get(1).durationTicks(), "twenty-tick modifier decrements each tick");
        for (int i = 0; i < 17; i++) {
            store.tick();
        }
        List<ModifierEntry> beforeLast = store.getModifiers(TARGET_A);
        c.equal(2, beforeLast.size(), "twenty-tick modifier still active before its final tick ends");
        c.equal(1, beforeLast.get(1).durationTicks(), "twenty-tick modifier has one tick left before final tick end");
        store.tick();
        List<ModifierEntry> afterTwenty = store.getModifiers(TARGET_A);
        c.equal(1, afterTwenty.size(), "twenty-tick modifier expires exactly at end of twentieth tick");
        c.equal(source("permanent"), afterTwenty.get(0).sourceId(), "permanent modifier survives all ticks");
        c.check(afterTwenty.get(0).isPermanent(), "surviving modifier is permanent");
        store.tick();
        c.equal(1, store.getModifiers(TARGET_A).size(), "permanent modifier survives further ticks");

        store.add(TARGET_A, entry("refresh", ModifierKeys.ALL_DAMAGE, ModifierOperation.FIXED, 7.0D, 0, 5));
        store.tick();
        store.tick();
        ModifierEntry reduced = null;
        for (ModifierEntry modifier : store.getModifiers(TARGET_A)) {
            if (modifier.sourceId().equals(source("refresh"))) {
                reduced = modifier;
            }
        }
        c.check(reduced != null && reduced.durationTicks() == 3, "five-tick modifier has three ticks left after two ticks");
        store.add(TARGET_A, entry("refresh", ModifierKeys.ALL_DAMAGE, ModifierOperation.PERCENT, 10.0D, 0, 5));
        ModifierEntry refreshed = null;
        for (ModifierEntry modifier : store.getModifiers(TARGET_A)) {
            if (modifier.sourceId().equals(source("refresh"))) {
                refreshed = modifier;
            }
        }
        c.check(refreshed != null && refreshed.durationTicks() == 5, "re-adding same source resets duration");
        c.check(refreshed != null && refreshed.operation() == ModifierOperation.PERCENT, "re-adding same source updates operation");
        store.add(TARGET_A, entry("zero_only", ModifierKeys.DEFENSE, ModifierOperation.FIXED, 1.0D, 0, 0));
        c.equal(1, store.getModifiers(TARGET_A, ModifierKeys.DEFENSE).size(), "zero-duration modifier active during current tick");
        store.tick();
        c.equal(0, store.getModifiers(TARGET_A, ModifierKeys.DEFENSE).size(), "zero-duration modifier removed at current tick end");
    }

    private static void orderingRules(CheckSupport c) {
        ModifierStore store = new ModifierStore();
        store.add(TARGET_A, entry("z_first_added", ModifierKeys.ALL_DAMAGE, ModifierOperation.PERCENT, 20.0D, 2, -1));
        store.add(TARGET_A, entry("a_second_added", ModifierKeys.PHYSICAL_DAMAGE, ModifierOperation.FIXED, 10.0D, 1, -1));
        store.add(TARGET_A, entry("m_third_added", DamageChannelRegistry.SLASH, ModifierOperation.MULTIPLY, 2.0D, 3, -1));
        List<ModifierEntry> all = store.getModifiers(TARGET_A);
        List<ModifierEntry> matched = ModifierChain.collectForChannel(all, DamageChannelKind.PHYSICAL,
                DamageChannelRegistry.SLASH, null);
        c.equal(3, matched.size(), "all registered modifiers match the slash channel");
        c.equal(source("z_first_added"), matched.get(0).sourceId(), "matched list retains registration order first");
        c.equal(source("a_second_added"), matched.get(1).sourceId(), "matched list retains registration order second");
        c.equal(source("m_third_added"), matched.get(2).sourceId(), "matched list retains registration order third");
        c.equal(264.0D, ModifierChain.apply(100.0D, matched), "ledger order with priorities reproduces 100 -> 110 -> 132 -> 264");
    }
}