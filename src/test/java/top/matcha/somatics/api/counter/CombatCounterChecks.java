package top.matcha.somatics.api.counter;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;
import top.matcha.somatics.api.modifier.ModifierOperation;
import top.matcha.somatics.common.counter.CombatCounterEngine;
import top.matcha.somatics.common.counter.CombatCounterStore;
import top.matcha.somatics.common.network.CombatCounterSyncPacket;

public class CombatCounterChecks {
	private static final UUID TARGET = UUID.fromString("00000000-0000-0000-0000-0000000000f1");
	private static final ResourceLocation DEF = id("counter_basic");
	private static final ResourceLocation RULES = id("counter_rules");
	private static final ResourceLocation AILMENT_A = id("ailment_a");
	private static final ResourceLocation AILMENT_B = id("ailment_b");
	private static final ResourceLocation GROUP = id("control_group");
	private static final ResourceLocation PART_HEAD = id("head");
	private static final ResourceLocation PART_TAIL = id("tail");
	private static final ResourceLocation PART_TAG = id("weak");

	private CombatCounterChecks() {
	}

	public static int run() {
		CheckSupport c = new CheckSupport();
		registrationRules(c);
		definitionRules(c);
		engineRules(c);
		modifierAndPreviewRules(c);
		partRuleRules(c);
		packetRules(c);
		return c.count();
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("somatics_check", "accum_" + path);
	}

	private static CounterGainRule gain(CounterGainSource source, float scale, float fixed) {
		return new CounterGainRule(source, scale, fixed);
	}

	private static ThresholdRule threshold(float value, ResourceLocation trigger) {
		return new ThresholdRule(value, trigger, true, 10.0F);
	}

	private static void registrationRules(CheckSupport c) {
		CombatCounterDefinition first = new CombatCounterDefinition(CounterScope.ENTITY, 0.0F, 100.0F, 0.5F, 2, 3, 0, List.of(gain(CounterGainSource.PACKET_CONTRIBUTION, 1.0F, 0.0F)), List.of(threshold(50.0F, AILMENT_A)));
		CombatCounterRegistry.register(DEF, first);
		CombatCounterRegistry.register(RULES, first);
		c.equal(first, CombatCounterRegistry.get(DEF).orElse(null), "registered counter retrievable");
		c.check(CombatCounterRegistry.isRegistered(DEF), "counter registration check");
		c.expectThrows(IllegalStateException.class, () -> {
			CombatCounterRegistry.register(DEF, first);
		}, "duplicate counter registration rejected");
		c.equal(first, CombatCounterRegistry.get(DEF).orElse(null), "duplicate keeps original counter");
		Map<ResourceLocation, CombatCounterDefinition> all = CombatCounterRegistry.getAll();
		c.check(all.containsKey(DEF), "counter registry snapshot contains definition");
		c.expectThrows(UnsupportedOperationException.class, () -> {
			all.clear();
		}, "counter registry snapshot immutable");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new CounterGainRule(CounterGainSource.BASE_DAMAGE, -1.0F, 0.0F);
		}, "negative gain scale rejected");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new CounterGainRule(CounterGainSource.BASE_DAMAGE, 1.0F, -1.0F);
		}, "negative gain fixed rejected");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new ThresholdRule(0.0F, AILMENT_A, true, 1.0F);
		}, "zero threshold rejected");
		c.check(!ModifierKeys.counterThresholdKey(DEF).equals(ModifierKeys.counterResistanceKey(DEF)), "counter modifier keys differ");
		c.check(!ModifierKeys.counterThresholdKey(DEF).equals(ModifierKeys.counterThresholdKey(RULES)), "per-counter threshold keys differ");
	}

	private static void definitionRules(CheckSupport c) {
		ThresholdRule low = new ThresholdRule(20.0F, AILMENT_A, 0, null, true, 5.0F);
		ThresholdRule high = new ThresholdRule(80.0F, AILMENT_B, 0, GROUP, false, 0.0F);
		CombatCounterDefinition sorted = new CombatCounterDefinition(CounterScope.ENTITY, 0.0F, 100.0F, 0.5F, 2, 2, 3, List.of(gain(CounterGainSource.PACKET_CONTRIBUTION, 1.0F, 0.0F)), List.of(high, low));
		c.equal(List.of(low, high), sorted.thresholds(), "thresholds sorted ascending");
		c.equal(3, sorted.priority(), "definition priority retained");
		c.equal(CounterScope.ENTITY, sorted.scope(), "definition scope retained");
		c.equal(2, sorted.maxResistanceLayers(), "max resistance layers retained");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new CombatCounterDefinition(CounterScope.ENTITY, 0.0F, 100.0F, 0.0F, 0, 0, 0, List.of(), List.of(low, new ThresholdRule(20.0F, AILMENT_B, true, 0.0F)));
		}, "duplicate threshold values rejected");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new CombatCounterDefinition(CounterScope.ENTITY, 10.0F, 5.0F, 0.0F, 0, 0, 0, List.of(), List.of());
		}, "initial value above max rejected");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new CombatCounterDefinition(CounterScope.ENTITY, 0.0F, 100.0F, 0.0F, 0, 0, 0, List.of(), List.of());
			new CombatCounterState(CounterScope.PART, null, DEF, 1.0F, 0, 0);
		}, "part scope without partId rejected");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new CombatCounterState(CounterScope.ENTITY, PART_HEAD, DEF, 1.0F, 0, 0);
		}, "entity scope with partId rejected");
	}

	private static void engineRules(CheckSupport c) {
		CombatCounterStore store = new CombatCounterStore();
		ThresholdRule first = new ThresholdRule(50.0F, AILMENT_A, 0, GROUP, true, 10.0F);
		ThresholdRule second = new ThresholdRule(90.0F, AILMENT_B, 0, null, false, 5.0F);
		CombatCounterDefinition definition = new CombatCounterDefinition(CounterScope.ENTITY, 0.0F, 100.0F, 0.5F, 3, 2, 0, List.of(), List.of(second, first));
		RecordingListener listener = new RecordingListener();
		CombatCounterEngine.ApplyResult add30 = CombatCounterEngine.apply(store, TARGET, null, DEF, definition, 30.0F, List.of(), false, listener);
		c.check(add30.changed() && listener.thresholds.isEmpty(), "below threshold changes value without trigger");
		c.equal(30.0F, store.get(TARGET, null, DEF).orElseThrow().value(), "value 30 stored");
		c.equal(3, store.get(TARGET, null, DEF).orElseThrow().decayDelayRemaining(), "gain resets decay delay");
		CombatCounterEngine.ApplyResult firstTrigger = CombatCounterEngine.apply(store, TARGET, null, DEF, definition, 20.0F, List.of(), false, listener);
		c.equal(AILMENT_A, firstTrigger.triggeredAilment(), "lowest threshold triggers first");
		c.equal(1, listener.thresholds.size(), "threshold event fired once");
		c.equal(AILMENT_A, listener.thresholds.get(0).rule().triggerId(), "threshold event carries lowest rule");
		c.equal(0.0F, firstTrigger.valueAfter(), "reset on trigger returns initial value");
		c.equal(1, firstTrigger.resistanceLayersAfter(), "trigger raises resistance layer");
		c.equal(60.0F, CombatCounterEngine.effectiveThreshold(DEF, first, 1, List.of()), "threshold increases by resistance step");
		CombatCounterEngine.ApplyResult belowNext = CombatCounterEngine.apply(store, TARGET, null, DEF, definition, 59.0F, List.of(), false, listener);
		c.equal(null, belowNext.triggeredAilment(), "layer-adjusted threshold blocks premature trigger");
		CombatCounterEngine.ApplyResult secondTrigger = CombatCounterEngine.apply(store, TARGET, null, DEF, definition, 1.0F, List.of(), false, listener);
		c.equal(AILMENT_A, secondTrigger.triggeredAilment(), "reaching layer-adjusted threshold triggers again");
		c.equal(2, secondTrigger.resistanceLayersAfter(), "resistance layers accumulate");
		CombatCounterEngine.ApplyResult capped = CombatCounterEngine.apply(store, TARGET, null, DEF, definition, 70.0F, List.of(), false, listener);
		c.equal(2, capped.resistanceLayersAfter(), "resistance layers capped by maxResistanceLayers");
		c.equal(0.0F, capped.valueAfter(), "capped trigger still resets value");

		CombatCounterStore noResetStore = new CombatCounterStore();
		ThresholdRule keep = new ThresholdRule(20.0F, AILMENT_A, 0, null, false, 0.0F);
		CombatCounterDefinition keepDefinition = new CombatCounterDefinition(CounterScope.ENTITY, 0.0F, 100.0F, 0.0F, 0, 5, 0, List.of(), List.of(keep));
		CombatCounterEngine.ApplyResult kept = CombatCounterEngine.apply(noResetStore, TARGET, null, DEF, keepDefinition, 25.0F, List.of(), false, listener);
		c.equal(25.0F, kept.valueAfter(), "resetOnTrigger false keeps reached value");
		c.equal(1, kept.resistanceLayersAfter(), "resetOnTrigger false still increments layers");
		CombatCounterEngine.ApplyResult keptAgain = CombatCounterEngine.apply(noResetStore, TARGET, null, DEF, keepDefinition, 1.0F, List.of(), false, listener);
		c.equal(26.0F, keptAgain.valueAfter(), "non-reset threshold stays above threshold");
		c.equal(AILMENT_A, keptAgain.triggeredAilment(), "non-reset threshold can trigger on next gain");

		CombatCounterStore blockedStore = new CombatCounterStore();
		CombatCounterDefinition blockedDefinition = new CombatCounterDefinition(CounterScope.ENTITY, 0.0F, 100.0F, 1.0F, 2, 5, 0, List.of(), List.of(first));
		RecordingListener blockedListener = new RecordingListener();
		blockedListener.blockAilment = AILMENT_A;
		CombatCounterEngine.ApplyResult blocked = CombatCounterEngine.apply(blockedStore, TARGET, null, DEF, blockedDefinition, 60.0F, List.of(), false, blockedListener);
		c.equal(null, blocked.triggeredAilment(), "cancelled ailment trigger not reported");
		c.equal(60.0F, blocked.valueAfter(), "blocked trigger retains accumulated value");
		c.equal(0, blocked.resistanceLayersAfter(), "blocked trigger keeps resistance layers");
		c.equal(1, blockedListener.ailments(), "blocked trigger still posted ailment event for cancellation");
		blockedListener.blockAilment = null;
		CombatCounterEngine.ApplyResult retried = CombatCounterEngine.apply(blockedStore, TARGET, null, DEF, blockedDefinition, 1.0F, List.of(), false, blockedListener);
		c.equal(AILMENT_A, retried.triggeredAilment(), "blocked threshold retried on next gain");
		c.equal(0.0F, retried.valueAfter(), "retried trigger resets after accepted");
		c.equal(1, retried.resistanceLayersAfter(), "retried accepted trigger raises resistance");

		CombatCounterStore clampStore = new CombatCounterStore();
		CombatCounterDefinition clampDefinition = new CombatCounterDefinition(CounterScope.ENTITY, 0.0F, 100.0F, 0.0F, 0, 5, 0, List.of(), List.of());
		CombatCounterEngine.ApplyResult clamped = CombatCounterEngine.apply(clampStore, TARGET, null, DEF, clampDefinition, 500.0F, List.of(), false, new RecordingListener());
		c.equal(100.0F, clamped.valueAfter(), "counter value clamped to maxValue");
		c.expectThrows(IllegalArgumentException.class, () -> {
			CombatCounterEngine.apply(clampStore, TARGET, null, DEF, clampDefinition, -1.0F, List.of(), false, new RecordingListener());
		}, "negative delta rejected by engine");
		c.expectThrows(IllegalArgumentException.class, () -> {
			CombatCounterEngine.apply(clampStore, TARGET, PART_HEAD, DEF, clampDefinition, 1.0F, List.of(), false, new RecordingListener());
		}, "entity-scoped counter rejects partId");
		CombatCounterDefinition partDefinition = new CombatCounterDefinition(CounterScope.PART, 0.0F, 100.0F, 0.0F, 0, 5, 0, List.of(), List.of());
		c.expectThrows(IllegalArgumentException.class, () -> {
			CombatCounterEngine.apply(clampStore, TARGET, null, DEF, partDefinition, 1.0F, List.of(), false, new RecordingListener());
		}, "part-scoped counter requires partId");
	}

	private static void modifierAndPreviewRules(CheckSupport c) {
		CombatCounterStore store = new CombatCounterStore();
		ThresholdRule rule = new ThresholdRule(50.0F, AILMENT_A, 0, null, true, 10.0F);
		CombatCounterDefinition definition = new CombatCounterDefinition(CounterScope.ENTITY, 0.0F, 100.0F, 0.0F, 0, 5, 0, List.of(), List.of(rule));
		List<ModifierEntry> modifiers = List.of(
				new ModifierEntry(id("threshold_source"), ModifierKeys.counterThresholdKey(DEF), ModifierOperation.FIXED, 10.0D, 0, -1),
				new ModifierEntry(id("resistance_source"), ModifierKeys.counterResistanceKey(DEF), ModifierOperation.FIXED, 5.0D, 0, -1));
		float expected = CombatCounterEngine.effectiveThreshold(DEF, rule, 1, modifiers);
		c.equal(75.0F, expected, "threshold and resistance modifier chain applied");
		c.equal(15.0D, CombatCounterEngine.effectiveResistanceStep(DEF, rule, modifiers), "resistance step modifier applied");
		RecordingListener listener = new RecordingListener();
		CombatCounterEngine.ApplyResult preview = CombatCounterEngine.apply(store, TARGET, null, DEF, definition, 75.0F, modifiers, true, listener);
		c.equal(AILMENT_A, preview.triggeredAilment(), "preview predicts threshold trigger");
		c.equal(0.0F, preview.valueAfter(), "preview predicts reset value");
		c.equal(1, preview.resistanceLayersAfter(), "preview predicts resistance layer");
		c.check(store.get(TARGET, null, DEF).isEmpty(), "preview does not mutate store");
		c.equal(1, listener.thresholds.size(), "preview invokes engine listener without runtime events");
	}

	private static void partRuleRules(CheckSupport c) {
		ResourceLocation restricted = id("restricted_part");
		PartRuleRegistry.register(PartRule.forPart(null, PART_HEAD, restricted));
		c.check(PartRuleRegistry.hasRules(restricted), "part rule registry reports restricted counter");
		PartRuleContext head = new PartRuleContext(TARGET, null, null, null, PART_HEAD, Set.of(PART_TAG), restricted, false);
		PartRuleContext tail = new PartRuleContext(TARGET, null, null, null, PART_TAIL, Set.of(PART_TAG), restricted, false);
		c.check(PartRuleRegistry.allows(restricted, head), "whitelisted part allowed");
		c.check(!PartRuleRegistry.allows(restricted, tail), "non-whitelisted part denied by default");
		ResourceLocation tagRestricted = id("restricted_tag");
		PartRuleRegistry.register(PartRule.forTag(null, PART_TAG, tagRestricted));
		PartRuleContext tagged = new PartRuleContext(TARGET, null, null, null, PART_TAIL, Set.of(PART_TAG), tagRestricted, false);
		c.check(PartRuleRegistry.allows(tagRestricted, tagged), "part tag whitelist matches");
		ResourceLocation conditioned = id("conditioned");
		PartRuleRegistry.register(new PartRule(null, PART_HEAD, null, conditioned, (context) -> {
			return context.preview();
		}));
		PartRuleContext previewHead = new PartRuleContext(TARGET, null, null, null, PART_HEAD, Set.of(), conditioned, true);
		c.check(PartRuleRegistry.allows(conditioned, previewHead), "part rule condition evaluated live and allows");
		c.check(!PartRuleRegistry.allows(conditioned, head), "part rule condition false denies");
		c.check(PartRuleRegistry.allows(id("unrestricted_part"), tail), "unrestricted counter defaults to allow");
	}

	private static void packetRules(CheckSupport c) {
		CombatCounterState entity = new CombatCounterState(CounterScope.ENTITY, null, DEF, 12.5F, 2, 3, List.of(25.0F, 75.0F));
		CombatCounterState part = new CombatCounterState(CounterScope.PART, PART_HEAD, RULES, 4.0F, 0, 1, List.of(10.0F));
		CombatCounterSyncPacket packet = new CombatCounterSyncPacket(42, List.of(entity, part));
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		packet.encode(buffer);
		CombatCounterSyncPacket decoded = CombatCounterSyncPacket.decode(buffer);
		c.equal(42, decoded.entityId(), "counter packet entity id roundtrip");
		c.equal(2, decoded.states().size(), "counter packet size roundtrip");
		c.equal(entity, decoded.states().get(0), "entity counter packet roundtrip");
		c.equal(part, decoded.states().get(1), "part counter packet roundtrip");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new CombatCounterState(CounterScope.ENTITY, null, DEF, 1.0F, 0, 0, List.of(Float.NaN));
		}, "non-finite threshold rejected in state snapshot");
	}

	private static class RecordingListener implements CombatCounterEngine.TriggerListener {
		private final List<CombatCounterTrigger> thresholds = new ArrayList<>();
		private int ailmentCalls;
		private ResourceLocation blockAilment;

		// 记录阈值达成事件.
		@Override
		public void thresholdReached(CombatCounterTrigger trigger) {
			thresholds.add(trigger);
		}

		// 记录异常触发事件并按配置决定是否阻断.
		@Override
		public boolean ailmentTriggered(CombatCounterTrigger trigger) {
			this.ailmentCalls++;
			return blockAilment == null || !blockAilment.equals(trigger.rule().triggerId());
		}

		private int ailments() {
			return ailmentCalls;
		}
	}
}