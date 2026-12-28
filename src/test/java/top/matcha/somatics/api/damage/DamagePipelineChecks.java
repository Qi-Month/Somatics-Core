package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.Event;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;
import top.matcha.somatics.api.modifier.ModifierOperation;
import top.matcha.somatics.api.shield.DurabilityHitResult;
import top.matcha.somatics.api.shield.DurabilityShieldSpec;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ImmunityShieldSpec;
import top.matcha.somatics.api.shield.ImmunityShieldState;
import top.matcha.somatics.api.shield.ProjectileDisposition;
import top.matcha.somatics.api.shield.ShieldBrokenEvent;
import top.matcha.somatics.api.shield.ShieldFilter;
import top.matcha.somatics.api.shield.ShieldHitEvent;
import top.matcha.somatics.api.shield.ShieldRicochetEvent;
import top.matcha.somatics.api.shield.ShieldPositioner;
import top.matcha.somatics.api.shield.ShieldResolver;
import top.matcha.somatics.api.shield.ShieldType;

/**
 * 受击管线框架、回执与事件自检（第 4 步）.
 */
public final class DamagePipelineChecks {

    private static final UUID TARGET = new UUID(7L, 11L);
    private static final ResourceLocation SHIELD_ID = id("check_shield");
    private static final ResourceLocation ARROW_OR_BULLET = id("arrow_or_bullet");
    private static final ResourceLocation ACCUM = id("fireblight");
    private static final double TOLERANCE = 1.0E-6D;

    private DamagePipelineChecks() {
    }

    public static int run() {
        DamageResolutionPipeline.clearHandlersForTests();
        CheckSupport c = new CheckSupport();
        try {
            stageOrder(c);
            handlerRegistry(c);
            normalBodyReceiptAndEvents(c);
            calculatorParity(c);
            previewAndDedupe(c);
            cancellationAndMutations(c);
            immunityShieldRules(c);
            durabilityShieldRules(c);
            receiptValidation(c);
        } finally {
            DamageResolutionPipeline.clearHandlersForTests();
        }
        return c.count();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("somatics_check", path);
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

    private static DamageCalculationInput input(double defense, Map<ResourceLocation, Double> baseStats,
                                                Map<ResourceLocation, Integer> hitzones,
                                                List<ModifierEntry> takenModifiers) {
        Map<ResourceLocation, Double> stats = new LinkedHashMap<>();
        stats.put(ModifierKeys.DEFENSE, defense);
        stats.putAll(baseStats);
        return new DamageCalculationInput(1000.0D, stats, List.of(), hitzones, takenModifiers);
    }

    private static DamagePacket packet(List<DamageChannelEntry> entries, ImpactSpec impact,
                                       Map<ResourceLocation, Float> accumulation, Object dedupeKey,
                                       AttackForm form, Set<ResourceLocation> traits) {
        return new DamagePacket(null, null, entries, impact, accumulation, null, null, dedupeKey, form, traits);
    }

    private static DamagePacket plain(List<DamageChannelEntry> entries, Object dedupeKey) {
        return packet(entries, null, Map.of(), dedupeKey, AttackForm.MELEE, Set.of());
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

    private static DurabilityShieldSpec durabilitySpec(String name, int boxes, double maxDurability,
                                                       Map<ResourceLocation, Integer> hitzones) {
        return new DurabilityShieldSpec(id(name), -1, maxDurability, boxes, positioner(boxes), hitzones);
    }

    private static void near(CheckSupport c, double expected, double actual, String message) {
        c.check(Double.isFinite(actual) && Math.abs(expected - actual) <= TOLERANCE,
                message + ": expected " + expected + " but was " + actual);
    }

    private static void nearF(CheckSupport c, double expected, float actual, String message) {
        c.check(Float.isFinite(actual) && Math.abs(expected - actual) <= TOLERANCE,
                message + ": expected " + expected + " but was " + actual);
    }

    private static void stageOrder(CheckSupport c) {
        c.equal(List.of(ResolutionStage.RECEIVE, ResolutionStage.DEDUPLICATE, ResolutionStage.HITZONE,
                        ResolutionStage.DEFENSE, ResolutionStage.ELEMENT_RESISTANCE, ResolutionStage.DAMAGE_MODIFIER,
                        ResolutionStage.DEFLECTION, ResolutionStage.SHIELD, ResolutionStage.FINAL_DAMAGE,
                        ResolutionStage.DURABILITY_HEALTH, ResolutionStage.STAGGER, ResolutionStage.ACCUMULATION,
                        ResolutionStage.PART_BREAK, ResolutionStage.RECEIPT),
                List.of(ResolutionStage.values()), "stage enum order is fixed");
        c.equal(6, ResolutionOutcome.values().length, "six resolution outcomes");
        c.check(DamageResultFlags.SHIELDED.getNamespace().equals("somatics_core"), "flag namespace");
    }

    private static void handlerRegistry(CheckSupport c) {
        for (ResolutionStage stage : List.of(ResolutionStage.RECEIVE, ResolutionStage.DEDUPLICATE,
                ResolutionStage.HITZONE, ResolutionStage.DEFENSE, ResolutionStage.ELEMENT_RESISTANCE,
                ResolutionStage.FINAL_DAMAGE, ResolutionStage.DURABILITY_HEALTH, ResolutionStage.RECEIPT)) {
            c.expectThrows(UnsupportedOperationException.class, () -> {
                DamageResolutionPipeline.registerHandler(stage, 0, context -> {
                });
            }, "stage " + stage + " rejects external handlers");
        }
        List<String> order = new ArrayList<>();
        DamageResolutionPipeline.registerHandler(ResolutionStage.DAMAGE_MODIFIER, 5, context -> {
            c.equal(ResolutionStage.DAMAGE_MODIFIER, context.currentStage(), "handler sees current stage");
            order.add("pos5");
            context.channel(DamageChannelRegistry.SLASH).setCurrentDamage(
                    context.channel(DamageChannelRegistry.SLASH).currentDamage() + 10.0D);
        });
        DamageResolutionPipeline.registerHandler(ResolutionStage.DAMAGE_MODIFIER, -5, context -> {
            order.add("neg5");
            context.channel(DamageChannelRegistry.SLASH).setCurrentDamage(
                    context.channel(DamageChannelRegistry.SLASH).currentDamage() * 2.0D);
        });
        DamageResolutionPipeline.registerHandler(ResolutionStage.DAMAGE_MODIFIER, 5, context -> {
            order.add("pos5b");
            context.channel(DamageChannelRegistry.SLASH).setCurrentDamage(
                    context.channel(DamageChannelRegistry.SLASH).currentDamage() + 2.0D);
        });
        c.equal(3, DamageResolutionPipeline.handlersFor(ResolutionStage.DAMAGE_MODIFIER).size(), "three handlers");
        HitReceipt receipt = DamageResolver.resolve(DamagePipelineRequest.body(
                plain(List.of(slash(100.0F)), new Object()), TARGET, DamageCalculationInput.baseline(1000.0D, 0.0D)));
        c.equal(List.of("neg5", "pos5", "pos5b"), order, "negative handler before core, non-negative after, stable tie");
        c.equal(212.0F, receipt.finalDamage(), "handler order affects final damage");
        DamageResolutionPipeline.clearHandlersForTests();
        c.expectThrows(UnsupportedOperationException.class, () -> {
            DamageResolutionPipeline.registerHandler(ResolutionStage.FINAL_DAMAGE, 0, context -> {
            });
        }, "cleared registry still rejects structural stages");
    }

    private static void normalBodyReceiptAndEvents(CheckSupport c) {
        List<ModifierEntry> taken = List.of(new ModifierEntry(id("taken"), ModifierKeys.ALL_DAMAGE,
                ModifierOperation.FIXED, 5.0D, 0, -1));
        DamageCalculationInput input = input(100.0D, stats(DamageChannelRegistry.FIRE, -100.0D),
                hitzones(DamageChannelRegistry.SLASH, 50, DamageChannelRegistry.FIRE, 100), taken);
        // slash: 100*0.5=50 -> defense 100 => 25; +5 => 30. fire: 50*2=100 -> +5 => 105. total 135.
        Map<ResourceLocation, Float> acc = new LinkedHashMap<>();
        acc.put(ACCUM, 12.5F);
        ImpactSpec impact = new ImpactSpec(ImpactLevel.INTERRUPT, 5, new Vec3(0.0D, 0.0D, 0.0D));
        DamagePacket packet = packet(List.of(slash(100.0F), fire(50.0F)), impact, acc, new Object(),
                AttackForm.MELEE, Set.of());
        RecordingPublisher pub = new RecordingPublisher(null);
        DamagePipelineRequest request = DamagePipelineRequest.bodyPart(packet, TARGET, input,
                id("head"), 2, Set.of(id("weak")));
        HitReceipt receipt = DamageResolver.resolve(request, 1L, new DamageDedupeTable(), pub);
        c.equal(ResolutionOutcome.SETTLED, receipt.outcome(), "normal body outcome");
        c.check(!receipt.invalidated(), "normal body not invalidated");
        c.equal(135.0F, receipt.finalDamage(), "normal body final damage matches chain");
        c.equal(135.0F, receipt.totalHealthDamage(), "step4 health placeholder equals final damage");
        c.equal(id("head"), receipt.partId(), "part id in receipt");
        c.equal(2, receipt.boxIndex(), "box index in receipt");
        c.equal(Set.of(id("weak")), receipt.partTags(), "part tags in receipt");
        c.equal(0, receipt.stageBefore(), "stage before");
        c.equal(0, receipt.stageAfter(), "step4 stage after placeholder");
        c.check(!receipt.broken() && !receipt.severed(), "not broken/severed");
        c.check(!receipt.deflected(), "not deflected");
        c.equal(ImpactLevel.INTERRUPT, receipt.staggerLevel(), "stagger level from impact");
        c.equal(2, receipt.channels().size(), "two channels");
        c.equal(List.of(DamageChannelRegistry.SLASH, DamageChannelRegistry.FIRE),
                new ArrayList<>(receipt.channels().keySet()), "channel order preserved");
        ChannelReceipt slashReceipt = receipt.channels().get(DamageChannelRegistry.SLASH);
        c.equal(50, slashReceipt.hitzonePercent(), "slash hitzone percent");
        nearF(c, 50.0D, slashReceipt.afterHitzone(), "slash after hitzone");
        nearF(c, 25.0D, slashReceipt.afterDefense(), "slash after defense");
        nearF(c, 25.0D, slashReceipt.afterResistance(), "slash after resistance unchanged");
        nearF(c, 30.0D, slashReceipt.afterModifiers(), "slash after modifiers");
        c.equal(30, slashReceipt.finalDamage(), "slash final");
        ChannelReceipt fireReceipt = receipt.channels().get(DamageChannelRegistry.FIRE);
        c.equal(100, fireReceipt.hitzonePercent(), "fire hitzone percent");
        nearF(c, 50.0D, fireReceipt.afterHitzone(), "fire after hitzone");
        nearF(c, 50.0D, fireReceipt.afterDefense(), "fire after defense unchanged");
        nearF(c, 100.0D, fireReceipt.afterResistance(), "fire after resistance -100");
        nearF(c, 105.0D, fireReceipt.afterModifiers(), "fire after modifiers");
        c.equal(105, fireReceipt.finalDamage(), "fire final");
        c.equal(Map.of(ACCUM, 12.5F), receipt.accumulations(), "step4 accumulation placeholder");
        c.check(receipt.triggeredStates().isEmpty(), "no triggered states in step4");
        c.equal(List.of(DamageReceiveEvent.class, DamageCalculatingEvent.class, DamageCalculatedEvent.class,
                DamageStaggerEvent.class, DamageResolvedEvent.class), pub.types(), "normal event order");
        DamageStaggerEvent staggerEvent = pub.last(DamageStaggerEvent.class);
        c.equal(ImpactLevel.INTERRUPT, staggerEvent.getStaggerLevel(), "stagger event level");
        DamageResolvedEvent resolvedEvent = pub.last(DamageResolvedEvent.class);
        c.equal(receipt, resolvedEvent.getReceipt(), "resolved event carries frozen receipt");
        c.equal(TARGET, resolvedEvent.getTargetId(), "resolved event target id");
        HitReceipt noPart = DamageResolver.resolve(DamagePipelineRequest.body(
                plain(List.of(slash(10.0F)), new Object()), TARGET, DamageCalculationInput.baseline(1000.0D, 0.0D)));
        c.equal(null, noPart.partId(), "no part id");
        c.equal(-1, noPart.boxIndex(), "no part box index");
        c.check(noPart.partTags().isEmpty(), "no part tags");
        c.equal(-1, noPart.stageBefore(), "no part stage before");
        c.equal(-1, noPart.stageAfter(), "no part stage after");
        c.check(!noPart.flags().contains(DamageResultFlags.ZERO_DAMAGE), "positive hit no zero_damage flag");
        HitReceipt zero = DamageResolver.resolve(DamagePipelineRequest.body(
                plain(List.of(slash(0.0F)), new Object()), TARGET, DamageCalculationInput.baseline(1000.0D, 0.0D)));
        c.equal(0.0F, zero.finalDamage(), "zero raw final zero");
        c.check(zero.flags().contains(DamageResultFlags.ZERO_DAMAGE), "zero damage flag");
    }

    private static void calculatorParity(CheckSupport c) {
        List<ModifierEntry> statMods = List.of(new ModifierEntry(id("def_mod"), ModifierKeys.DEFENSE,
                ModifierOperation.PERCENT, 25.0D, 0, -1));
        List<ModifierEntry> taken = List.of(new ModifierEntry(id("taken_mod"), ModifierKeys.PHYSICAL_DAMAGE,
                ModifierOperation.MULTIPLY, 0.8D, 0, -1));
        Map<ResourceLocation, Double> bases = stats(ModifierKeys.DEFENSE, 80.0D,
                DamageChannelRegistry.FIRE, 30.0D);
        Map<ResourceLocation, Integer> hz = hitzones(DamageChannelRegistry.SLASH, 45,
                DamageChannelRegistry.FIRE, 70);
        DamageCalculationInput input = new DamageCalculationInput(500.0D, bases, statMods, hz, taken);
        DamagePacket packet = plain(List.of(slash(120.0F), fire(60.0F)), new Object());
        DamageCalculationResult expected = DamageCalculator.calculate(packet, input);
        HitReceipt receipt = DamageResolver.resolve(DamagePipelineRequest.body(packet, TARGET, input));
        c.equal(expected.totalFinalDamage(), (int) receipt.finalDamage(), "pipeline total matches calculator");
        for (ChannelDamageResult expectedChannel : expected.channels()) {
            ChannelReceipt actual = receipt.channels().get(expectedChannel.channelId());
            c.check(actual != null, "channel present");
            nearF(c, expectedChannel.afterHitzone(), actual.afterHitzone(), "parity afterHitzone");
            nearF(c, expectedChannel.afterDefense(), actual.afterDefense(), "parity afterDefense");
            nearF(c, expectedChannel.afterResistance(), actual.afterResistance(), "parity afterResistance");
            nearF(c, expectedChannel.afterModifiers(), actual.afterModifiers(), "parity afterModifiers");
            c.equal(expectedChannel.finalDamage(), actual.finalDamage(), "parity final");
        }
    }

    private static void previewAndDedupe(CheckSupport c) {
        DamageDedupeTable table = new DamageDedupeTable();
        RecordingPublisher pub = new RecordingPublisher(null);
        DamagePacket packet = plain(List.of(slash(100.0F), fire(50.0F)), new Object());
        DamagePipelineRequest request = DamagePipelineRequest.body(packet, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D));
        HitReceipt preview = DamageResolver.resolve(request.asPreview(), 1L, table, pub);
        c.equal(ResolutionOutcome.PREVIEW, preview.outcome(), "preview outcome");
        c.check(!preview.invalidated(), "preview invalidated false");
        c.equal(150.0F, preview.finalDamage(), "preview predicted damage");
        c.equal(150.0F, preview.totalHealthDamage(), "preview predicted health damage");
        c.equal(0, table.size(), "preview does not register dedupe");
        c.check(pub.events.isEmpty(), "preview posts no events");
        HitReceipt first = DamageResolver.resolve(request, 1L, table, pub);
        c.equal(ResolutionOutcome.SETTLED, first.outcome(), "first resolve settles after preview");
        c.equal(1, table.size(), "first resolve registered one dedupe key");
        RecordingPublisher dupPub = new RecordingPublisher(null);
        HitReceipt duplicate = DamageResolver.resolve(request, 1L, table, dupPub);
        c.equal(ResolutionOutcome.DUPLICATE, duplicate.outcome(), "same tick duplicate");
        c.check(duplicate.invalidated(), "duplicate invalidated");
        c.equal(0.0F, duplicate.finalDamage(), "duplicate zero damage");
        c.check(duplicate.flags().contains(DamageResultFlags.DUPLICATE), "duplicate flag");
        c.equal(List.of(DamageReceiveEvent.class), dupPub.types(), "duplicate only posts receive event");
        HitReceipt nextTick = DamageResolver.resolve(request, 2L, table, new RecordingPublisher(null));
        c.equal(ResolutionOutcome.SETTLED, nextTick.outcome(), "next tick resolves again");
        c.equal(1, table.size(), "table cleared and re-registered next tick");

        Object sharedKey = new Object();
        DamageDedupeTable keyTable = new DamageDedupeTable();
        DamagePipelineRequest reqOne = DamagePipelineRequest.body(
                plain(List.of(slash(10.0F)), sharedKey), TARGET, DamageCalculationInput.baseline(1000.0D, 0.0D));
        DamagePipelineRequest reqTwo = DamagePipelineRequest.body(
                plain(List.of(slash(20.0F)), sharedKey), TARGET, DamageCalculationInput.baseline(1000.0D, 0.0D));
        c.equal(ResolutionOutcome.SETTLED, DamageResolver.resolve(reqOne, 3L, keyTable, DamageEventPublisher.NOOP).outcome(),
                "explicit dedupe key first");
        HitReceipt keyDup = DamageResolver.resolve(reqTwo, 3L, keyTable, DamageEventPublisher.NOOP);
        c.equal(ResolutionOutcome.DUPLICATE, keyDup.outcome(), "different packet same dedupeKey instance is duplicate");
        HitReceipt later = DamageResolver.resolve(reqTwo, 4L, keyTable, DamageEventPublisher.NOOP);
        c.equal(ResolutionOutcome.SETTLED, later.outcome(), "new tick same key settles");
        c.equal(20.0F, later.finalDamage(), "later uses its own packet");
    }

    private static void cancellationAndMutations(CheckSupport c) {
        DamageDedupeTable table = new DamageDedupeTable();
        DamagePipelineRequest request = DamagePipelineRequest.body(
                plain(List.of(slash(100.0F)), new Object()), TARGET, DamageCalculationInput.baseline(1000.0D, 0.0D));
        RecordingPublisher cancelReceive = new RecordingPublisher(event -> {
            if (event instanceof DamageReceiveEvent) {
                ((DamageReceiveEvent) event).cancel("receive cancelled");
            }
        });
        HitReceipt cancelled = DamageResolver.resolve(request, 1L, table, cancelReceive);
        c.equal(ResolutionOutcome.CANCELLED, cancelled.outcome(), "receive cancel outcome");
        c.check(cancelled.invalidated(), "cancelled invalidated");
        c.equal(0.0F, cancelled.finalDamage(), "cancelled zero damage");
        c.check(cancelled.flags().contains(DamageResultFlags.CANCELLED), "cancelled flag");
        c.equal(0, table.size(), "receive cancel does not register dedupe");
        c.equal(List.of(DamageReceiveEvent.class), cancelReceive.types(), "receive cancel only posts receive");
        c.equal(ResolutionOutcome.SETTLED, DamageResolver.resolve(request, 1L, table, DamageEventPublisher.NOOP).outcome(),
                "same tick can resolve after receive cancel");

        DamageDedupeTable table2 = new DamageDedupeTable();
        RecordingPublisher calcCancel = new RecordingPublisher(event -> {
            if (event instanceof DamageCalculatingEvent) {
                ((DamageCalculatingEvent) event).cancel("calculating cancelled");
            }
        });
        HitReceipt calcCancelled = DamageResolver.resolve(request, 1L, table2, calcCancel);
        c.equal(ResolutionOutcome.CANCELLED, calcCancelled.outcome(), "calculating cancel outcome");
        c.equal(1, table2.size(), "calculating cancel keeps dedupe registered");
        c.equal(List.of(DamageReceiveEvent.class, DamageCalculatingEvent.class), calcCancel.types(),
                "calculating cancel stops later events");
        HitReceipt afterCalcCancel = DamageResolver.resolve(request, 1L, table2, DamageEventPublisher.NOOP);
        c.equal(ResolutionOutcome.DUPLICATE, afterCalcCancel.outcome(), "dedupe key stays occupied after calculating cancel");

        RecordingPublisher rewrite = new RecordingPublisher(event -> {
            if (event instanceof DamageCalculatingEvent) {
                DamageCalculatingEvent calculating = (DamageCalculatingEvent) event;
                nearF(c, 100.0D, calculating.getRawDamage(DamageChannelRegistry.SLASH), "calculating event raw view");
                calculating.setRawDamage(DamageChannelRegistry.SLASH, 200.0F);
                calculating.addFlag(DamageChannelRegistry.SLASH, DamageFlag.IGNORE_DEFENSE);
            }
        });
        HitReceipt rewritten = DamageResolver.resolve(request, 1L, new DamageDedupeTable(), rewrite);
        c.equal(200.0F, rewritten.finalDamage(), "calculating event rewrites raw and ignores defense");
        nearF(c, 200.0D, rewritten.channels().get(DamageChannelRegistry.SLASH).rawDamage(), "rewritten raw in receipt");
        c.check(rewritten.channels().get(DamageChannelRegistry.SLASH).flags().contains(DamageFlag.IGNORE_DEFENSE),
                "rewritten flag in receipt");

        RecordingPublisher rewriteFinal = new RecordingPublisher(event -> {
            if (event instanceof DamageCalculatedEvent) {
                DamageCalculatedEvent calculated = (DamageCalculatedEvent) event;
                c.equal(100, calculated.getFinalDamage(DamageChannelRegistry.SLASH), "calculated event sees rounded value");
                c.equal(100, calculated.getTotalFinalDamage(), "calculated event total before rewrite");
                calculated.setFinalDamage(DamageChannelRegistry.SLASH, 777);
                c.equal(777, calculated.getTotalFinalDamage(), "calculated event total after rewrite");
            }
        });
        HitReceipt finalRewritten = DamageResolver.resolve(request, 1L, new DamageDedupeTable(), rewriteFinal);
        c.equal(777.0F, finalRewritten.finalDamage(), "calculated event rewrites final damage");
        c.equal(777.0F, finalRewritten.totalHealthDamage(), "rewritten final affects health placeholder");
        c.equal(777, finalRewritten.channels().get(DamageChannelRegistry.SLASH).finalDamage(), "channel final rewritten");

        DamageDedupeTable table3 = new DamageDedupeTable();
        RecordingPublisher calcFinalCancel = new RecordingPublisher(event -> {
            if (event instanceof DamageCalculatedEvent) {
                ((DamageCalculatedEvent) event).cancel("final cancelled");
            }
        });
        HitReceipt finalCancelled = DamageResolver.resolve(request, 1L, table3, calcFinalCancel);
        c.equal(ResolutionOutcome.CANCELLED, finalCancelled.outcome(), "calculated cancel outcome");
        c.check(finalCancelled.invalidated(), "calculated cancel invalidated");
        c.equal(1, table3.size(), "calculated cancel keeps dedupe registered");
        c.equal(ResolutionOutcome.DUPLICATE,
                DamageResolver.resolve(request, 1L, table3, DamageEventPublisher.NOOP).outcome(),
                "calculated cancel dedupe remains occupied");

        DamageResolutionPipeline.clearHandlersForTests();
        DamageResolutionPipeline.registerHandler(ResolutionStage.STAGGER, 0, context -> {
            context.setStaggerLevel(null);
        });
        DamagePacket impactPacket = packet(List.of(slash(10.0F)), new ImpactSpec(ImpactLevel.STAGGER, 10,
                new Vec3(0.0D, 0.0D, 0.0D)), Map.of(), new Object(), AttackForm.MELEE, Set.of());
        RecordingPublisher staggerPub = new RecordingPublisher(null);
        HitReceipt resisted = DamageResolver.resolve(DamagePipelineRequest.body(impactPacket, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D)), 1L, new DamageDedupeTable(), staggerPub);
        c.equal(null, resisted.staggerLevel(), "positive stagger handler can clear stagger");
        c.check(!staggerPub.contains(DamageStaggerEvent.class), "no stagger event when cleared");
        DamageResolutionPipeline.clearHandlersForTests();
        DamageResolutionPipeline.registerHandler(ResolutionStage.DEFLECTION, 0, context -> {
            context.markDeflected();
        });
        RecordingPublisher deflectPub = new RecordingPublisher(null);
        HitReceipt deflected = DamageResolver.resolve(request, 1L, new DamageDedupeTable(), deflectPub);
        c.check(deflected.deflected(), "deflection handler marks deflected");
        c.check(deflected.flags().contains(DamageResultFlags.DEFLECTED), "deflected flag");
        c.check(deflectPub.contains(DamageDeflectedEvent.class), "DamageDeflectedEvent posted");
        DamageResolutionPipeline.clearHandlersForTests();
    }

    private static void immunityShieldRules(CheckSupport c) {
        ImmunityShieldSpec all = new ImmunityShieldSpec(SHIELD_ID, ShieldFilter.ALL, -1, ProjectileDisposition.KILL);
        ImmunityShieldState allState = new ImmunityShieldState(all, -1);
        Map<ResourceLocation, Float> acc = Map.of(ACCUM, 20.0F);
        ImpactSpec impact = new ImpactSpec(ImpactLevel.KNOCKDOWN, 10, new Vec3(0.0D, 0.0D, 0.0D));
        DamagePacket melee = packet(List.of(slash(100.0F), fire(50.0F)), impact, acc, new Object(),
                AttackForm.MELEE, Set.of());
        RecordingPublisher meleePub = new RecordingPublisher(null);
        HitReceipt invalidated = DamageResolver.resolve(DamagePipelineRequest.bodyWithShield(melee, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D), allState), 1L, new DamageDedupeTable(), meleePub);
        c.equal(ResolutionOutcome.INVALIDATED, invalidated.outcome(), "immunity invalidates melee hit");
        c.check(invalidated.invalidated(), "immunity invalidated flag");
        c.equal(0.0F, invalidated.finalDamage(), "immunity zero final damage");
        c.equal(0.0F, invalidated.totalHealthDamage(), "immunity zero health damage");
        c.equal(SHIELD_ID, invalidated.shieldSourceId(), "immunity source id");
        c.equal(ShieldType.IMMUNITY, invalidated.shieldType(), "immunity type");
        c.check(invalidated.shieldInvalidated(), "shieldInvalidated true");
        c.check(!invalidated.shieldHit(), "immunity not shieldHit");
        c.check(!invalidated.projectileDeflected(), "melee not projectile deflected");
        c.equal(null, invalidated.projectileDisposition(), "melee no disposition");
        c.equal(null, invalidated.staggerLevel(), "immunity no stagger");
        c.check(invalidated.accumulations().isEmpty(), "immunity no accumulation");
        c.check(invalidated.channels().size() == 2, "immunity receipt keeps channels");
        c.equal(0, invalidated.channels().get(DamageChannelRegistry.SLASH).finalDamage(), "immunity channel final zero");
        c.equal(0, invalidated.channels().get(DamageChannelRegistry.FIRE).finalDamage(), "immunity fire final zero");
        c.check(invalidated.flags().contains(DamageResultFlags.SHIELDED), "immunity shielded flag");
        c.equal(List.of(DamageReceiveEvent.class, DamageCalculatingEvent.class, DamageResolvedEvent.class),
                meleePub.types(), "immunity event order without final/stagger");
        c.check(ShieldFilter.ALL.matches(melee), "ALL filter matches melee physical + elemental");

        Set<ResourceLocation> arrowTraits = Set.of(ARROW_OR_BULLET);
        ShieldFilter projectileFilter = new ShieldFilter(Set.of(), Set.of(), Set.of(), Set.of(),
                Set.of(AttackForm.PROJECTILE), Set.of(ARROW_OR_BULLET));
        ImmunityShieldSpec deflectSpec = new ImmunityShieldSpec(SHIELD_ID, projectileFilter, -1,
                ProjectileDisposition.DROP);
        ImmunityShieldState deflectState = new ImmunityShieldState(deflectSpec, -1);
        DamagePacket projectile = packet(List.of(slash(30.0F)), null, Map.of(), new Object(),
                AttackForm.PROJECTILE, arrowTraits);
        c.check(projectileFilter.matches(projectile), "projectile filter matches shared arrow/bullet trait");
        c.check(!projectileFilter.matches(melee), "projectile filter rejects melee");
        c.check(!projectileFilter.matches(packet(List.of(slash(30.0F)), null, Map.of(), new Object(),
                AttackForm.PROJECTILE, Set.of())), "projectile filter rejects missing trait");
        RecordingPublisher projectilePub = new RecordingPublisher(null);
        HitReceipt ricochet = DamageResolver.resolve(DamagePipelineRequest.bodyWithShield(projectile, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D), deflectState), 1L, new DamageDedupeTable(),
                projectilePub);
        c.equal(ResolutionOutcome.INVALIDATED, ricochet.outcome(), "projectile immunity invalidated");
        c.check(ricochet.projectileDeflected(), "projectileDeflected true");
        c.equal(ProjectileDisposition.DROP, ricochet.projectileDisposition(), "disposition DROP in receipt");
        c.check(ricochet.flags().contains(DamageResultFlags.DEFLECTED), "deflected flag for projectile");
        c.equal(List.of(DamageReceiveEvent.class, DamageCalculatingEvent.class, ShieldRicochetEvent.class,
                DamageResolvedEvent.class), projectilePub.types(), "ricochet event order");
        ShieldRicochetEvent ricochetEvent = projectilePub.last(ShieldRicochetEvent.class);
        c.equal(TARGET, ricochetEvent.getTargetId(), "ricochet event target id");
        c.equal(deflectSpec, ricochetEvent.getSpec(), "ricochet event spec");
        c.equal(projectile, ricochetEvent.getPacket(), "ricochet event packet");
        c.equal(ProjectileDisposition.DROP, ricochetEvent.getDisposition(), "ricochet event disposition");
        c.equal(null, ricochetEvent.getTarget(), "pure ricochet event has null entity");

        HitReceipt previewImmunity = DamageResolver.resolve(DamagePipelineRequest.bodyWithShield(melee, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D), allState).asPreview(), 1L, new DamageDedupeTable(),
                new RecordingPublisher(null));
        c.equal(ResolutionOutcome.PREVIEW, previewImmunity.outcome(), "preview immunity outcome PREVIEW");
        c.check(!previewImmunity.invalidated(), "preview invalidated false even if shield would invalidate");
        c.check(previewImmunity.shieldInvalidated(), "preview predicts shieldInvalidated");
        c.equal(0.0F, previewImmunity.finalDamage(), "preview immunity zero predicted damage");

        DamagePacket bypassAll = packet(List.of(slash(100.0F, DamageFlag.IGNORE_SHIELD),
                fire(50.0F, DamageFlag.IGNORE_SHIELD)), null, Map.of(), new Object(), AttackForm.MELEE, Set.of());
        HitReceipt bypassed = DamageResolver.resolve(DamagePipelineRequest.bodyWithShield(bypassAll, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D), allState), 1L, new DamageDedupeTable(),
                new RecordingPublisher(null));
        c.equal(ResolutionOutcome.SETTLED, bypassed.outcome(), "IGNORE_SHIELD all channels bypasses immunity");
        c.check(!bypassed.invalidated(), "bypassed not invalidated");
        c.equal(150.0F, bypassed.finalDamage(), "bypassed damage reaches body");
        c.equal(null, bypassed.shieldSourceId(), "bypass no shield source");
        c.check(!bypassed.flags().contains(DamageResultFlags.SHIELDED), "bypass no shielded flag");
        c.check(bypassed.flags().contains(DamageResultFlags.SHIELD_BYPASSED), "bypass flag present");

        DamagePacket mixed = packet(List.of(slash(100.0F, DamageFlag.IGNORE_SHIELD), fire(50.0F)), null, Map.of(),
                new Object(), AttackForm.MELEE, Set.of());
        HitReceipt mixedResult = DamageResolver.resolve(DamagePipelineRequest.bodyWithShield(mixed, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D), allState), 1L, new DamageDedupeTable(),
                new RecordingPublisher(null));
        c.equal(ResolutionOutcome.INVALIDATED, mixedResult.outcome(), "mixed IGNORE_SHIELD still invalidated by immunity");

        ImmunityShieldSpec waterOnly = new ImmunityShieldSpec(SHIELD_ID, new ShieldFilter(Set.of(), Set.of(),
                Set.of(DamageChannelRegistry.WATER), Set.of(), Set.of(), Set.of()), -1, ProjectileDisposition.KILL);
        HitReceipt notMatched = DamageResolver.resolve(DamagePipelineRequest.bodyWithShield(melee, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D), new ImmunityShieldState(waterOnly, -1)), 1L,
                new DamageDedupeTable(), new RecordingPublisher(null));
        c.equal(ResolutionOutcome.SETTLED, notMatched.outcome(), "non-matching filter does not trigger shield");
        c.equal(150.0F, notMatched.finalDamage(), "non-matching damage normal");
        c.equal(null, notMatched.shieldSourceId(), "non-matching no shield fields");
    }

    private static void durabilityShieldRules(CheckSupport c) {
        Map<ResourceLocation, Integer> shieldHitzones = hitzones(DamageChannelRegistry.SLASH, 50,
                DamageChannelRegistry.FIRE, 100);
        DurabilityShieldSpec spec = durabilitySpec("veil", 2, 180.5D, shieldHitzones);
        DurabilityShieldState state = new DurabilityShieldState(spec, -1, 180.5D);
        DamageCalculationInput hostInput = input(100.0D, stats(DamageChannelRegistry.FIRE, -100.0D),
                hitzones(DamageChannelRegistry.SLASH, 10), List.of());
        // slash: 100*50%=50 -> defense 100 => 25. fire: 40*100%=40 -> resistance -100 => 80. total 105.
        DamagePacket packet = packet(List.of(slash(100.0F), fire(40.0F)),
                new ImpactSpec(ImpactLevel.KNOCKDOWN, 40, new Vec3(0.0D, 0.0D, 0.0D)),
                Map.of(ACCUM, 30.0F), new Object(), AttackForm.MELEE, Set.of());
        RecordingPublisher pub = new RecordingPublisher(null);
        DamagePipelineRequest request = DamagePipelineRequest.shieldHit(packet, TARGET, hostInput, state, 1);
        HitReceipt receipt = DamageResolver.resolve(request, 1L, new DamageDedupeTable(), pub);
        c.equal(ResolutionOutcome.SETTLED, receipt.outcome(), "durability shield hit settled");
        c.check(!receipt.invalidated(), "shield hit not invalidated");
        c.equal(0.0F, receipt.finalDamage(), "shield hit body final zero");
        c.equal(0.0F, receipt.totalHealthDamage(), "shield hit body health zero");
        c.check(receipt.shieldHit(), "shieldHit true");
        c.equal(spec.sourceId(), receipt.shieldSourceId(), "shield source id");
        c.equal(ShieldType.DURABILITY, receipt.shieldType(), "shield type durability");
        c.check(!receipt.shieldInvalidated(), "durability not shieldInvalidated");
        near(c, 105.0D, receipt.shieldDurabilityDamage(), "shield durability damage computed with shield hitzones");
        near(c, 0.0D, receipt.shieldOverkill(), "no overkill");
        near(c, 75.5D, receipt.shieldRemainingDurability(), "remaining durability");
        c.check(!receipt.shieldBroken(), "not broken");
        c.equal(null, receipt.partId(), "shield hit has no body part id");
        c.equal(1, receipt.boxIndex(), "shield box index");
        c.check(receipt.partTags().isEmpty(), "shield hit no part tags");
        c.equal(-1, receipt.stageBefore(), "shield hit no body stage");
        c.equal(-1, receipt.stageAfter(), "shield hit stage after -1");
        c.check(!receipt.broken() && !receipt.severed(), "shield hit broken/severed false");
        c.equal(null, receipt.staggerLevel(), "shield hit no body stagger");
        c.check(receipt.accumulations().isEmpty(), "shield hit does not propagate accumulation");
        c.check(receipt.triggeredStates().isEmpty(), "shield hit no triggered states");
        c.check(receipt.flags().contains(DamageResultFlags.SHIELDED), "shield hit shielded flag");
        ChannelReceipt slashChannel = receipt.channels().get(DamageChannelRegistry.SLASH);
        ChannelReceipt fireChannel = receipt.channels().get(DamageChannelRegistry.FIRE);
        c.equal(50, slashChannel.hitzonePercent(), "shield slash hitzone used not host hitzone");
        c.equal(25, slashChannel.finalDamage(), "shield slash final 25");
        c.equal(100, fireChannel.hitzonePercent(), "shield fire hitzone 100");
        c.equal(80, fireChannel.finalDamage(), "shield fire final 80 with -100 resistance");
        nearF(c, 40.0D, fireChannel.afterHitzone(), "shield fire after hitzone");
        nearF(c, 80.0D, fireChannel.afterResistance(), "shield fire after resistance");
        c.equal(List.of(DamageReceiveEvent.class, DamageCalculatingEvent.class, DamageCalculatedEvent.class,
                ShieldHitEvent.class, DamageResolvedEvent.class), pub.types(), "shield hit event order");
        ShieldHitEvent hitEvent = pub.last(ShieldHitEvent.class);
        c.equal(TARGET, hitEvent.getTargetId(), "shield hit event target");
        c.equal(spec, hitEvent.getSpec(), "shield hit event spec");
        near(c, 180.5D, hitEvent.getRemainingBefore(), "shield hit event remaining before");
        near(c, 105.0D, hitEvent.getHitResult().damageApplied(), "shield hit event applied");
        near(c, 75.5D, hitEvent.getHitResult().remainingDurability(), "shield hit event remaining after");
        c.equal(null, hitEvent.getTarget(), "pure shield hit event has null entity");
        c.check(!pub.contains(ShieldBrokenEvent.class), "not broken no broken event");
        c.check(!pub.contains(ShieldRicochetEvent.class), "durability hit no ricochet event");

        HitReceipt preview = DamageResolver.resolve(request.asPreview(), 1L, new DamageDedupeTable(),
                pub = new RecordingPublisher(null));
        c.equal(ResolutionOutcome.PREVIEW, preview.outcome(), "shield hit preview outcome");
        c.check(!preview.invalidated(), "shield hit preview invalidated false");
        near(c, 105.0D, preview.shieldDurabilityDamage(), "shield hit preview predicted damage");
        near(c, 75.5D, preview.shieldRemainingDurability(), "shield hit preview predicted remaining");
        c.check(pub.events.isEmpty(), "shield hit preview posts no events");

        DurabilityShieldSpec brittleSpec = durabilitySpec("brittle", 1, 50.0D, Map.of());
        DurabilityShieldState brittleState = new DurabilityShieldState(brittleSpec, -1, 50.0D);
        DamagePacket heavy = packet(List.of(slash(100.0F)), null, Map.of(), new Object(), AttackForm.MELEE, Set.of());
        RecordingPublisher brokenPub = new RecordingPublisher(null);
        HitReceipt broken = DamageResolver.resolve(DamagePipelineRequest.shieldHit(heavy, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D), brittleState, 0), 1L, new DamageDedupeTable(), brokenPub);
        c.check(broken.shieldHit(), "broken hit shieldHit");
        c.check(broken.shieldBroken(), "broken flag true");
        near(c, 50.0D, broken.shieldDurabilityDamage(), "broken applied capped at remaining");
        near(c, 50.0D, broken.shieldOverkill(), "broken overkill beyond remaining");
        near(c, 0.0D, broken.shieldRemainingDurability(), "broken remaining zero");
        c.check(broken.flags().contains(DamageResultFlags.SHIELD_BROKEN), "broken result flag");
        c.equal(List.of(DamageReceiveEvent.class, DamageCalculatingEvent.class, DamageCalculatedEvent.class,
                ShieldHitEvent.class, ShieldBrokenEvent.class, DamageResolvedEvent.class), brokenPub.types(),
                "broken event order");
        ShieldBrokenEvent brokenEvent = brokenPub.last(ShieldBrokenEvent.class);
        c.equal(brittleSpec, brokenEvent.getSpec(), "broken event spec");
        near(c, 50.0D, brokenEvent.getHitResult().overkill(), "broken event overkill");
        c.check(brokenEvent.getHitResult().broken(), "broken event result broken");

        DurabilityShieldSpec zeroSpec = durabilitySpec("zero", 1, 100.0D, hitzones(DamageChannelRegistry.SLASH, 0));
        DurabilityShieldState zeroState = new DurabilityShieldState(zeroSpec, -1, 100.0D);
        HitReceipt zeroHit = DamageResolver.resolve(DamagePipelineRequest.shieldHit(heavy, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D), zeroState, 0), 1L, new DamageDedupeTable(),
                new RecordingPublisher(null));
        c.check(zeroHit.shieldHit(), "zero hitzone still shield hit");
        near(c, 0.0D, zeroHit.shieldDurabilityDamage(), "zero hitzone no durability damage");
        near(c, 100.0D, zeroHit.shieldRemainingDurability(), "zero hitzone remaining unchanged");
        c.check(!zeroHit.shieldBroken(), "zero hitzone not broken");
        c.equal(0, zeroHit.channels().get(DamageChannelRegistry.SLASH).finalDamage(), "zero hitzone channel final zero");

        DamagePacket bypass = packet(List.of(slash(100.0F, DamageFlag.IGNORE_SHIELD)), null, Map.of(), new Object(),
                AttackForm.MELEE, Set.of());
        HitReceipt bypassed = DamageResolver.resolve(DamagePipelineRequest.shieldHit(bypass, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D), state, 0), 1L, new DamageDedupeTable(),
                new RecordingPublisher(null));
        c.equal(ResolutionOutcome.INVALIDATED, bypassed.outcome(), "IGNORE_SHIELD shield target bypass invalidated");
        c.check(bypassed.invalidated(), "shield target bypass invalidated flag");
        c.check(!bypassed.shieldHit(), "bypass not shieldHit");
        near(c, 0.0D, bypassed.shieldDurabilityDamage(), "bypass no durability damage");
        c.check(bypassed.flags().contains(DamageResultFlags.SHIELD_BYPASSED), "shield target bypass flag");
        c.check(!bypassed.flags().contains(DamageResultFlags.SHIELDED), "bypass no shielded flag");

        DamageDedupeTable sharedTable = new DamageDedupeTable();
        Object sharedKey = new Object();
        DamagePacket bodyPacket = packet(List.of(slash(12.0F)), null, Map.of(), sharedKey, AttackForm.MELEE, Set.of());
        DamagePacket shieldPacket = packet(List.of(slash(12.0F)), null, Map.of(), sharedKey, AttackForm.MELEE, Set.of());
        HitReceipt bodyHit = DamageResolver.resolve(DamagePipelineRequest.body(bodyPacket, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D)), 9L, sharedTable, DamageEventPublisher.NOOP);
        HitReceipt shieldHit = DamageResolver.resolve(DamagePipelineRequest.shieldHit(shieldPacket, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D), state, 0), 9L, sharedTable, DamageEventPublisher.NOOP);
        c.equal(ResolutionOutcome.SETTLED, bodyHit.outcome(), "body hit registered in shared dedupe table");
        c.equal(ResolutionOutcome.SETTLED, shieldHit.outcome(), "shield hit same key/tick different scope settles");
        HitReceipt shieldDup = DamageResolver.resolve(DamagePipelineRequest.shieldHit(shieldPacket, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D), state, 0), 9L, sharedTable, DamageEventPublisher.NOOP);
        c.equal(ResolutionOutcome.DUPLICATE, shieldDup.outcome(), "same shield box/target/key duplicate");
        HitReceipt otherBox = DamageResolver.resolve(DamagePipelineRequest.shieldHit(shieldPacket, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D), state, 1), 9L, sharedTable, DamageEventPublisher.NOOP);
        c.equal(ResolutionOutcome.SETTLED, otherBox.outcome(), "different shield box is separate dedupe scope");
    }

    private static void receiptValidation(CheckSupport c) {
        DamagePacket packet = plain(List.of(slash(100.0F), fire(20.0F)), new Object());
        DamagePipelineRequest request = DamagePipelineRequest.body(packet, TARGET,
                DamageCalculationInput.baseline(1000.0D, 0.0D));
        HitReceipt receipt = DamageResolver.resolve(request);
        c.expectThrows(UnsupportedOperationException.class, () -> {
            receipt.channels().clear();
        }, "channels immutable");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            receipt.flags().add(id("x"));
        }, "flags immutable");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            receipt.accumulations().put(id("x"), 1.0F);
        }, "accumulations immutable");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            receipt.partTags().add(id("x"));
        }, "part tags immutable");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ChannelReceipt(DamageChannelRegistry.SLASH, 100.0F, Set.of(), 101, 1.0F, 1.0F, 1.0F, 1.0F, 1);
        }, "hitzone percent > 100 rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ChannelReceipt(DamageChannelRegistry.SLASH, 100.0F, Set.of(), 50, Float.NaN, 1.0F, 1.0F, 1.0F, 1);
        }, "non-finite channel value rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ChannelReceipt(DamageChannelRegistry.SLASH, 100.0F, Set.of(), 50, 1.0F, 1.0F, 1.0F, 1.0F, -1);
        }, "negative channel final rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new HitReceipt(ResolutionOutcome.SETTLED, 10.0F, 10.0F, false, null, -1, Set.of(), -1, -1, false,
                    false, false, null, Map.of(), SHIELD_ID, ShieldType.DURABILITY, false, false, null, false,
                    5.0D, 0.0D, 0.0D, false, Map.of(), Set.of(), Set.of());
        }, "shield durability without shieldHit rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new HitReceipt(ResolutionOutcome.SETTLED, 10.0F, 10.0F, false, null, -1, Set.of(), -1, -1, false,
                    false, false, null, Map.of(), null, null, false, true, null, false, 0.0D, 0.0D, 0.0D, false,
                    Map.of(), Set.of(), Set.of());
        }, "projectileDeflected without disposition rejected");
        Map<ResourceLocation, ChannelReceipt> badChannels = new LinkedHashMap<>();
        badChannels.put(DamageChannelRegistry.FIRE, receipt.channels().get(DamageChannelRegistry.SLASH));
        c.expectThrows(IllegalArgumentException.class, () -> {
            new HitReceipt(ResolutionOutcome.SETTLED, 10.0F, 10.0F, false, null, -1, Set.of(), -1, -1, false,
                    false, false, null, badChannels, null, null, false, false, null, false, 0.0D, 0.0D, 0.0D, false,
                    Map.of(), Set.of(), Set.of());
        }, "channel map key mismatch rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new HitReceipt(ResolutionOutcome.SETTLED, -1.0F, 0.0F, false, null, -1, Set.of(), -1, -1, false,
                    false, false, null, Map.of(), null, null, false, false, null, false, 0.0D, 0.0D, 0.0D, false,
                    Map.of(), Set.of(), Set.of());
        }, "negative hit final rejected");
        c.expectThrows(NullPointerException.class, () -> {
            new HitReceipt(null, 0.0F, 0.0F, false, null, -1, Set.of(), -1, -1, false, false, false, null,
                    Map.of(), null, null, false, false, null, false, 0.0D, 0.0D, 0.0D, false, Map.of(), Set.of(),
                    Set.of());
        }, "null outcome rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DamagePipelineRequest(packet, TARGET, DamageCalculationInput.baseline(1000.0D, 0.0D), id("head"),
                    -1, Set.of(), 0, false, false, null, false, false);
        }, "part hit requires non-negative boxIndex");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DamagePipelineRequest(packet, TARGET, DamageCalculationInput.baseline(1000.0D, 0.0D), null, 0,
                    Set.of(), 0, false, false, null, false, false);
        }, "no-part hit rejects boxIndex other than -1");
        DurabilityShieldSpec spec = durabilitySpec("bad", 1, 50.0D, Map.of());
        DurabilityShieldState state = new DurabilityShieldState(spec, -1, 50.0D);
        c.expectThrows(IllegalArgumentException.class, () -> {
            DamagePipelineRequest.shieldHit(packet, TARGET, DamageCalculationInput.baseline(1000.0D, 0.0D), state, 1);
        }, "shield box index out of range rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DamagePipelineRequest(packet, TARGET, DamageCalculationInput.baseline(1000.0D, 0.0D), id("head"), 0,
                    Set.of(), 0, false, false, new ImmunityShieldState(new ImmunityShieldSpec(SHIELD_ID,
                    ShieldFilter.ALL, -1, ProjectileDisposition.KILL), -1), true, false);
        }, "shieldTarget requires durability shield state");
        c.expectThrows(IllegalArgumentException.class, () -> {
            ShieldResolver.applyDurabilityDamage(new DurabilityShieldState(spec, -1, 0.0D), 10.0D);
        }, "zero remaining durability state rejected by resolver");
    }

    private static final class RecordingPublisher implements DamageEventPublisher {

        private final List<Event> events = new ArrayList<>();
        private final Consumer<Event> hook;

        private RecordingPublisher(Consumer<Event> hook) {
            this.hook = hook;
        }

        @Override
        public void post(Event event) {
            events.add(event);
            if (hook != null) {
                hook.accept(event);
            }
        }

        private List<Class<?>> types() {
            List<Class<?>> types = new ArrayList<>();
            for (Event event : events) {
                types.add(event.getClass());
            }
            return types;
        }

        private boolean contains(Class<?> type) {
            for (Event event : events) {
                if (type.isInstance(event)) {
                    return true;
                }
            }
            return false;
        }

        private <T extends Event> T last(Class<T> type) {
            for (int index = events.size() - 1; index >= 0; index--) {
                Event event = events.get(index);
                if (type.isInstance(event)) {
                    return type.cast(event);
                }
            }
            throw new AssertionError("No event of type " + type.getSimpleName() + " was published");
        }
    }
}