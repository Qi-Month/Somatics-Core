package top.matcha.somatics.api.stagger;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.Event;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.damage.AttackForm;
import top.matcha.somatics.api.damage.DamageCalculationInput;
import top.matcha.somatics.api.damage.DamageChannelEntry;
import top.matcha.somatics.api.damage.DamageChannelRegistry;
import top.matcha.somatics.api.damage.DamageDedupeTable;
import top.matcha.somatics.api.damage.DamageEventPublisher;
import top.matcha.somatics.api.damage.DamagePacket;
import top.matcha.somatics.api.damage.DamageResolutionPipeline;
import top.matcha.somatics.api.damage.DamageResolver;
import top.matcha.somatics.api.damage.DamageResultFlags;
import top.matcha.somatics.api.damage.DamageStaggerEvent;
import top.matcha.somatics.api.damage.DamagePipelineRequest;
import top.matcha.somatics.api.damage.HitReceipt;
import top.matcha.somatics.api.damage.ImpactLevel;
import top.matcha.somatics.api.damage.ImpactSpec;
import top.matcha.somatics.api.damage.ResolutionStage;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;
import top.matcha.somatics.api.modifier.ModifierOperation;
import top.matcha.somatics.common.network.StaggerSyncPacket;
import top.matcha.somatics.common.stagger.StaggerClientCache;

/**
 * 硬直 API 层自检：类型注册、霸体/抗性计算、优先级、管线接入、同步包与客户端倒计时.
 */
public final class StaggerChecks {

    private static final UUID TARGET = UUID.fromString("00000000-0000-0000-0000-0000000000e1");
    private static final ResourceLocation FROG = ResourceLocation.fromNamespaceAndPath("somatics_check", "impact_frog");
    private static final ResourceLocation HEAVY = ResourceLocation.fromNamespaceAndPath("somatics_check", "impact_heavy");
    private static final ResourceLocation SPECIFIC = ResourceLocation.fromNamespaceAndPath("somatics_check", "stagger_specific_resistance");

    private StaggerChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        registrationRules(c);
        impactRules(c);
        calculatorRules(c);
        resolutionAndStateRules(c);
        pipelineRules(c);
        packetAndClientRules(c);
        return c.count();
    }

    private static ResourceLocation source(String name) {
        return ResourceLocation.fromNamespaceAndPath("somatics_check", "impact_source_" + name);
    }

    private static ModifierEntry modifier(ResourceLocation key, ModifierOperation operation, double value) {
        return new ModifierEntry(source(key.getPath()), key, operation, value, 0, -1);
    }

    private static void registrationRules(CheckSupport c) {
        c.check(ImpactTypeRegistry.isRegistered(ImpactTypeRegistry.PHYSICAL), "built-in physical type registered");
        c.check(ImpactTypeRegistry.isRegistered(ImpactTypeRegistry.ROAR), "built-in roar type registered");
        c.check(ImpactTypeRegistry.isRegistered(ImpactTypeRegistry.WIND), "built-in wind type registered");
        c.check(ImpactTypeRegistry.isRegistered(ImpactTypeRegistry.TREMOR), "built-in tremor type registered");
        ImpactTypeDefinition physical = ImpactTypeRegistry.require(ImpactTypeRegistry.PHYSICAL);
        c.equal(0, physical.priority(), "physical base type priority is zero");
        c.check(!physical.hasSpecificResistance(), "physical has no specific resistance key");
        ImpactTypeDefinition roar = ImpactTypeRegistry.require(ImpactTypeRegistry.ROAR);
        c.equal(ModifierKeys.ROAR_RESISTANCE, roar.resistanceKey(), "roar uses roar_resistance key");
        c.equal(ModifierKeys.WIND_RESISTANCE, ImpactTypeRegistry.require(ImpactTypeRegistry.WIND).resistanceKey(), "wind uses wind_resistance key");
        c.equal(ModifierKeys.TREMOR_RESISTANCE, ImpactTypeRegistry.require(ImpactTypeRegistry.TREMOR).resistanceKey(), "tremor uses tremor_resistance key");
        ImpactTypeDefinition frog = new ImpactTypeDefinition(-1, SPECIFIC);
        ImpactTypeRegistry.register(FROG, frog);
        ImpactTypeRegistry.register(HEAVY, new ImpactTypeDefinition(5, null));
        c.equal(frog, ImpactTypeRegistry.require(FROG), "custom impact type retrievable after registration");
        c.equal(5, ImpactTypeRegistry.require(HEAVY).priority(), "custom priority stored");
        c.expectThrows(IllegalStateException.class, () -> {
            ImpactTypeRegistry.register(FROG, new ImpactTypeDefinition(99, null));
        }, "duplicate impact type registration rejected");
        c.equal(frog, ImpactTypeRegistry.require(FROG), "duplicate registration keeps original definition");
        c.expectThrows(IllegalArgumentException.class, () -> {
            ImpactTypeRegistry.require(source("unregistered_type"));
        }, "unknown impact type require throws");
        c.check(ImpactTypeRegistry.get(source("unregistered_type")).isEmpty(), "unknown impact type get empty");
        c.expectThrows(NullPointerException.class, () -> ImpactTypeRegistry.get(null), "null impact type lookup rejected");
        Map<ResourceLocation, ImpactTypeDefinition> all = ImpactTypeRegistry.getAll();
        c.check(all.containsKey(FROG) && all.containsKey(HEAVY), "registry snapshot contains custom types");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            all.clear();
        }, "impact registry snapshot immutable");
    }

    private static void impactRules(CheckSupport c) {
        c.equal(1, ImpactLevel.INTERRUPT.rank(), "INTERRUPT rank is 1");
        c.equal(2, ImpactLevel.STAGGER.rank(), "STAGGER rank is 2");
        c.equal(3, ImpactLevel.SIT_DOWN.rank(), "SIT_DOWN rank is 3");
        c.equal(4, ImpactLevel.KNOCKDOWN.rank(), "KNOCKDOWN rank is 4");
        c.equal(5, ImpactLevel.LAUNCH.rank(), "LAUNCH rank is 5");
        ImpactSpec legacy = new ImpactSpec(ImpactLevel.STAGGER, 10, Vec3.ZERO);
        c.equal(ImpactTypeRegistry.PHYSICAL, legacy.kind(), "legacy three-argument ImpactSpec defaults to physical");
        ImpactSpec custom = new ImpactSpec(ImpactLevel.INTERRUPT, 4, new Vec3(0.0D, 0.2D, 0.0D), FROG);
        c.equal(FROG, custom.kind(), "custom impact type retained");
        c.equal(4, custom.staggerTicks(), "custom impact ticks retained");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ImpactSpec(ImpactLevel.STAGGER, 10, Vec3.ZERO, source("unregistered_impact"));
        }, "unregistered impact type rejected by ImpactSpec");
        c.expectThrows(NullPointerException.class, () -> {
            new ImpactSpec(ImpactLevel.STAGGER, 10, Vec3.ZERO, null);
        }, "null impact type rejected by ImpactSpec");
    }

    private static void calculatorRules(CheckSupport c) {
        ImpactSpec raw = new ImpactSpec(ImpactLevel.STAGGER, 20, new Vec3(1.0D, 0.5D, 0.0D));
        StaggerResolution baseline = StaggerCalculator.calculate(raw, List.of());
        c.equal(0, baseline.superArmorLevel(), "default super armor level is zero");
        c.equal(0.0D, baseline.resistancePercent(), "default stagger resistance is zero");
        c.equal(20, baseline.finalTicks(), "no resistance keeps raw ticks");
        c.equal(new Vec3(1.0D, 0.5D, 0.0D), baseline.knockback(), "no resistance keeps knockback");
        c.check(baseline.hardStagger() && baseline.applied() && !baseline.resisted(), "baseline impact is effective");
        c.equal(0, baseline.typePriority(), "physical resolution keeps type priority");

        StaggerResolution armor2 = StaggerCalculator.calculate(raw, List.of(modifier(ModifierKeys.SUPER_ARMOR_LEVEL, ModifierOperation.FIXED, 2.0D)));
        c.equal(2, armor2.superArmorLevel(), "super armor chain returns two");
        c.equal(0, armor2.finalTicks(), "level equal to armor is resisted");
        c.equal(Vec3.ZERO, armor2.knockback(), "armor resisted impact clears knockback");
        c.check(armor2.armorResisted() && armor2.resisted() && !armor2.applied(), "armor resistance flags");
        ImpactSpec sitDown = new ImpactSpec(ImpactLevel.SIT_DOWN, 20, new Vec3(1.0D, 0.5D, 0.0D));
        StaggerResolution aboveArmor = StaggerCalculator.calculate(sitDown,
                List.of(modifier(ModifierKeys.SUPER_ARMOR_LEVEL, ModifierOperation.FIXED, 2.0D)));
        c.equal(20, aboveArmor.finalTicks(), "level above armor passes normally");
        c.check(!aboveArmor.armorResisted(), "level above armor not resisted");
        StaggerResolution armorCap = StaggerCalculator.calculate(new ImpactSpec(ImpactLevel.LAUNCH, 20, Vec3.ZERO),
                List.of(modifier(ModifierKeys.SUPER_ARMOR_LEVEL, ModifierOperation.FIXED, 99.0D)));
        c.equal(5, armorCap.superArmorLevel(), "super armor capped at five");
        c.check(armorCap.armorResisted(), "launch resisted by capped armor five");
        StaggerResolution armorFloor = StaggerCalculator.calculate(raw,
                List.of(modifier(ModifierKeys.SUPER_ARMOR_LEVEL, ModifierOperation.FIXED, -10.0D)));
        c.equal(0, armorFloor.superArmorLevel(), "negative super armor clamps to zero");
        StaggerResolution armorRounded = StaggerCalculator.calculate(raw,
                List.of(modifier(ModifierKeys.SUPER_ARMOR_LEVEL, ModifierOperation.FIXED, 1.5D)));
        c.equal(2, armorRounded.superArmorLevel(), "super armor rounds half up");

        StaggerResolution half = StaggerCalculator.calculate(raw,
                List.of(modifier(ModifierKeys.STAGGER_RESISTANCE, ModifierOperation.FIXED, 50.0D)));
        c.equal(50.0D, half.resistancePercent(), "generic resistance read from modifier");
        c.equal(10, half.finalTicks(), "fifty percent resistance halves ticks");
        c.equal(new Vec3(0.5D, 0.25D, 0.0D), half.knockback(), "fifty percent resistance scales knockback");
        c.check(!half.resisted(), "partial resistance does not negate stagger");
        StaggerResolution rounded = StaggerCalculator.calculate(new ImpactSpec(ImpactLevel.STAGGER, 21, Vec3.ZERO),
                List.of(modifier(ModifierKeys.STAGGER_RESISTANCE, ModifierOperation.FIXED, 50.0D)));
        c.equal(11, rounded.finalTicks(), "ten point five ticks rounds half up to eleven");
        StaggerResolution minimum = StaggerCalculator.calculate(new ImpactSpec(ImpactLevel.STAGGER, 1, Vec3.ZERO),
                List.of(modifier(ModifierKeys.STAGGER_RESISTANCE, ModifierOperation.FIXED, 50.0D)));
        c.equal(1, minimum.finalTicks(), "positive raw stagger keeps at least one tick after rounding");
        StaggerResolution immune = StaggerCalculator.calculate(raw,
                List.of(modifier(ModifierKeys.STAGGER_RESISTANCE, ModifierOperation.FIXED, 100.0D)));
        c.equal(0, immune.finalTicks(), "hundred percent resistance negates stagger");
        c.equal(Vec3.ZERO, immune.knockback(), "hundred percent resistance negates knockback");
        c.check(immune.resistanceNegated() && immune.resisted() && !immune.applied(), "resistance negation flags");

        ImpactSpec frog = new ImpactSpec(ImpactLevel.STAGGER, 20, new Vec3(2.0D, 0.0D, 0.0D), FROG);
        StaggerResolution specificOnly = StaggerCalculator.calculate(frog,
                List.of(modifier(SPECIFIC, ModifierOperation.FIXED, 50.0D)));
        c.equal(50.0D, specificOnly.resistancePercent(), "custom specific resistance key applied");
        c.equal(10, specificOnly.finalTicks(), "custom specific resistance halves ticks");
        StaggerResolution physicalIgnoresSpecific = StaggerCalculator.calculate(raw,
                List.of(modifier(SPECIFIC, ModifierOperation.FIXED, 50.0D),
                        modifier(ModifierKeys.ROAR_RESISTANCE, ModifierOperation.FIXED, 50.0D)));
        c.equal(0.0D, physicalIgnoresSpecific.resistancePercent(), "physical ignores other types specific keys");
        StaggerResolution combined = StaggerCalculator.calculate(frog,
                List.of(modifier(ModifierKeys.STAGGER_RESISTANCE, ModifierOperation.FIXED, 25.0D),
                        modifier(SPECIFIC, ModifierOperation.FIXED, 25.0D)));
        c.equal(50.0D, combined.resistancePercent(), "generic and specific resistance add together");
        StaggerResolution capped = StaggerCalculator.calculate(frog,
                List.of(modifier(ModifierKeys.STAGGER_RESISTANCE, ModifierOperation.FIXED, 80.0D),
                        modifier(SPECIFIC, ModifierOperation.FIXED, 50.0D)));
        c.equal(100.0D, capped.resistancePercent(), "combined resistance capped at one hundred");
        ImpactSpec roar = new ImpactSpec(ImpactLevel.STAGGER, 20, Vec3.ZERO, ImpactTypeRegistry.ROAR);
        StaggerResolution roarResisted = StaggerCalculator.calculate(roar,
                List.of(modifier(ModifierKeys.ROAR_RESISTANCE, ModifierOperation.FIXED, 100.0D)));
        c.equal(100.0D, roarResisted.resistancePercent(), "built-in roar uses roar_resistance key");
        c.equal(0, roarResisted.finalTicks(), "roar resistance can fully negate roar stagger");
        StaggerResolution frogPriority = StaggerCalculator.calculate(frog, List.of());
        c.equal(-1, frogPriority.typePriority(), "resolution carries registered type priority");

        ImpactSpec pureKnockback = new ImpactSpec(ImpactLevel.INTERRUPT, 0, new Vec3(2.0D, 0.0D, 0.0D));
        StaggerResolution knockOnly = StaggerCalculator.calculate(pureKnockback,
                List.of(modifier(ModifierKeys.STAGGER_RESISTANCE, ModifierOperation.FIXED, 50.0D)));
        c.equal(0, knockOnly.finalTicks(), "zero stagger ticks produces no hard stagger");
        c.equal(new Vec3(1.0D, 0.0D, 0.0D), knockOnly.knockback(), "pure knockback scaled by resistance");
        c.check(knockOnly.knockbackOnly() && knockOnly.applied() && !knockOnly.hardStagger(), "pure knockback classification");
        StaggerResolution zeroImpact = StaggerCalculator.calculate(new ImpactSpec(ImpactLevel.INTERRUPT, 0, Vec3.ZERO), List.of());
        c.check(!zeroImpact.applied() && !zeroImpact.resisted(), "zero ticks and zero knockback produce no effect");
        StaggerResolution pureBlocked = StaggerCalculator.calculate(pureKnockback,
                List.of(modifier(ModifierKeys.STAGGER_RESISTANCE, ModifierOperation.FIXED, 100.0D)));
        c.check(!pureBlocked.applied() && pureBlocked.resistanceNegated(), "full resistance also negates pure knockback");
    }

    private static void resolutionAndStateRules(CheckSupport c) {
        c.expectThrows(IllegalArgumentException.class, () -> {
            new StaggerResolution(ImpactTypeRegistry.PHYSICAL, 0, ImpactLevel.STAGGER, 10, 10, Vec3.ZERO, 6, 0.0D, false, false, false);
        }, "resolution rejects armor level above five");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new StaggerResolution(ImpactTypeRegistry.PHYSICAL, 0, ImpactLevel.STAGGER, 10, 10, Vec3.ZERO, 0, 101.0D, false, false, false);
        }, "resolution rejects resistance over one hundred");
        StaggerResolution base = new StaggerResolution(ImpactTypeRegistry.PHYSICAL, 0, ImpactLevel.STAGGER, 10, 10, Vec3.ZERO, 5, 100.0D, true, true, false);
        c.check(base.resisted(), "unoverridden resisted resolution reports resisted");
        StaggerResolution overridden = base.withLevel(ImpactLevel.LAUNCH).withFinalTicks(4).withKnockback(new Vec3(0.0D, 1.0D, 0.0D));
        c.check(overridden.overridden() && !overridden.resisted() && overridden.applied(), "overridden resolution is effective");
        c.equal(ImpactLevel.LAUNCH, overridden.level(), "withLevel changes level");
        c.equal(4, overridden.finalTicks(), "withFinalTicks changes final ticks");
        c.equal(new Vec3(0.0D, 1.0D, 0.0D), overridden.knockback(), "withKnockback changes vector");
        c.expectThrows(IllegalArgumentException.class, () -> base.withFinalTicks(-1), "withFinalTicks rejects negative");
        c.expectThrows(NullPointerException.class, () -> base.withLevel(null), "withLevel rejects null");
        StaggerState state = new StaggerState(FROG, 7, ImpactLevel.STAGGER, 10, 10, new Vec3(1.0D, 0.0D, 0.0D), source("state"));
        c.equal(2, state.levelRank(), "state exposes impact rank");
        c.equal(5, state.withRemaining(5).remainingTicks(), "state withRemaining creates decremented snapshot");
        c.equal(10, state.remainingTicks(), "withRemaining leaves original unchanged");
        c.expectThrows(IllegalArgumentException.class, () -> state.withRemaining(0), "state rejects remaining zero");
        c.expectThrows(IllegalArgumentException.class, () -> state.withRemaining(11), "state rejects remaining above total");
        c.expectThrows(IllegalArgumentException.class, () -> new StaggerState(FROG, 7, ImpactLevel.STAGGER, 0, 0, Vec3.ZERO, source("bad")), "state rejects total zero");
        c.expectThrows(IllegalArgumentException.class, () -> new StaggerState(FROG, 7, ImpactLevel.STAGGER, 3, 2, new Vec3(Double.NaN, 0.0D, 0.0D), source("bad")), "state rejects non-finite knockback");
        c.check(StaggerState.comparePriority(1, ImpactLevel.INTERRUPT, 0, ImpactLevel.LAUNCH) > 0, "higher type priority outranks lower even at lower level");
        c.check(StaggerState.comparePriority(0, ImpactLevel.KNOCKDOWN, 0, ImpactLevel.SIT_DOWN) > 0, "same type priority compares level rank");
        c.equal(0, StaggerState.comparePriority(1, ImpactLevel.STAGGER, 1, ImpactLevel.STAGGER), "identical priorities compare equal");
    }

    private static DamageCalculationInput staggerInput(List<ModifierEntry> statModifiers) {
        Map<ResourceLocation, Double> stats = new LinkedHashMap<>();
        stats.put(ModifierKeys.DEFENSE, 0.0D);
        return new DamageCalculationInput(1000.0D, stats, statModifiers, Map.of(), List.of());
    }

    private static DamagePacket impactPacket(ImpactSpec impact, Object key) {
        DamageChannelEntry slash = new DamageChannelEntry(DamageChannelRegistry.SLASH, 10.0F,
                ResourceLocation.fromNamespaceAndPath("somatics_check", "slash"), null, Set.of());
        return new DamagePacket(null, null, List.of(slash), impact, Map.of(), null, null, key, AttackForm.MELEE, Set.of());
    }

    private static void pipelineRules(CheckSupport c) {
        List<Event> events = new ArrayList<>();
        DamageEventPublisher publisher = events::add;
        HitReceipt normal = DamageResolver.resolve(DamagePipelineRequest.body(
                impactPacket(new ImpactSpec(ImpactLevel.STAGGER, 10, Vec3.ZERO), new Object()), TARGET,
                staggerInput(List.of())), 1L, new DamageDedupeTable(), publisher);
        c.equal(ImpactLevel.STAGGER, normal.staggerLevel(), "baseline pipeline reports effective stagger level");
        c.check(!normal.flags().contains(DamageResultFlags.STAGGER_RESISTED), "normal impact has no resisted flag");
        c.check(events.stream().anyMatch(event -> event instanceof DamageStaggerEvent), "effective impact publishes DamageStaggerEvent");
        DamageStaggerEvent normalEvent = (DamageStaggerEvent) events.stream().filter(event -> event instanceof DamageStaggerEvent).findFirst().orElseThrow();
        c.equal(10, normalEvent.getStaggerResolution().finalTicks(), "normal event exposes computed final ticks");
        c.equal(ImpactTypeRegistry.PHYSICAL, normalEvent.getImpact().kind(), "normal event exposes original impact");

        HitReceipt armored = DamageResolver.resolve(DamagePipelineRequest.body(
                impactPacket(new ImpactSpec(ImpactLevel.SIT_DOWN, 10, Vec3.ZERO), new Object()), TARGET,
                staggerInput(List.of(modifier(ModifierKeys.SUPER_ARMOR_LEVEL, ModifierOperation.FIXED, 3.0D)))), 1L,
                new DamageDedupeTable(), publisher);
        c.equal(null, armored.staggerLevel(), "armored hit reports no effective stagger level");
        c.check(armored.flags().contains(DamageResultFlags.STAGGER_RESISTED), "armored hit adds stagger_resisted flag");
        c.equal(10.0F, armored.finalDamage(), "armored hit still applies damage");
        HitReceipt resisted = DamageResolver.resolve(DamagePipelineRequest.body(
                impactPacket(new ImpactSpec(ImpactLevel.STAGGER, 10, new Vec3(1.0D, 0.0D, 0.0D)), new Object()), TARGET,
                staggerInput(List.of(modifier(ModifierKeys.STAGGER_RESISTANCE, ModifierOperation.FIXED, 100.0D)))), 1L,
                new DamageDedupeTable(), publisher);
        c.equal(null, resisted.staggerLevel(), "full resistance reports no effective level");
        c.check(resisted.flags().contains(DamageResultFlags.STAGGER_RESISTED), "full resistance adds stagger_resisted flag");
        c.check(!resisted.flags().contains(DamageResultFlags.KNOCKBACK_ONLY), "fully resisted impact not flagged knockback only");
        HitReceipt knockOnly = DamageResolver.resolve(DamagePipelineRequest.body(
                impactPacket(new ImpactSpec(ImpactLevel.INTERRUPT, 0, new Vec3(2.0D, 0.0D, 0.0D)), new Object()), TARGET,
                staggerInput(List.of())), 1L, new DamageDedupeTable(), publisher);
        c.equal(null, knockOnly.staggerLevel(), "pure knockback reports null stagger level");
        c.check(knockOnly.flags().contains(DamageResultFlags.KNOCKBACK_ONLY), "pure knockback adds knockback_only flag");
        c.equal(10.0F, knockOnly.finalDamage(), "pure knockback does not alter damage");

        DamageResolutionPipeline.registerHandler(ResolutionStage.STAGGER, 1, context -> {
            context.setStaggerTicks(7);
            context.setStaggerKnockback(new Vec3(0.0D, 1.0D, 0.0D));
            context.setStaggerLevel(ImpactLevel.LAUNCH);
        });
        List<Event> rewrittenEvents = new ArrayList<>();
        HitReceipt rewritten = DamageResolver.resolve(DamagePipelineRequest.body(
                impactPacket(new ImpactSpec(ImpactLevel.STAGGER, 20, Vec3.ZERO), new Object()), TARGET,
                staggerInput(List.of())), 1L, new DamageDedupeTable(), rewrittenEvents::add);
        c.equal(ImpactLevel.LAUNCH, rewritten.staggerLevel(), "positive handler overrides effective level");
        DamageStaggerEvent rewrittenEvent = (DamageStaggerEvent) rewrittenEvents.stream()
                .filter(event -> event instanceof DamageStaggerEvent).findFirst().orElseThrow();
        c.equal(7, rewrittenEvent.getStaggerResolution().finalTicks(), "handler override ticks reflected in event resolution");
        c.equal(new Vec3(0.0D, 1.0D, 0.0D), rewrittenEvent.getStaggerResolution().knockback(), "handler override knockback reflected in resolution");
        c.equal(ImpactLevel.LAUNCH, rewrittenEvent.getStaggerLevel(), "handler override level reflected in event");
        c.check(!rewrittenEvent.getStaggerResolution().resisted(), "overridden resolution not marked resisted");
    }

    private static StaggerState state(String type, int priority, ImpactLevel level, int total, int remaining,
                                       Vec3 knockback, String sourceName) {
        return new StaggerState(ResourceLocation.fromNamespaceAndPath("somatics_check", type), priority, level, total,
                remaining, knockback, source(sourceName));
    }

    private static void packetAndClientRules(CheckSupport c) {
        StaggerState high = state("pkt_high", 2, ImpactLevel.LAUNCH, 20, 15, new Vec3(0.25D, 1.5D, -0.5D), "pkt_a");
        StaggerState low = state("pkt_low", -1, ImpactLevel.STAGGER, 8, 8, Vec3.ZERO, "pkt_b");
        List<StaggerState> list = List.of(high, low);
        StaggerSyncPacket packet = new StaggerSyncPacket(77, list);
        c.equal(77, packet.entityId(), "stagger packet keeps entity id");
        c.equal(list, packet.states(), "stagger packet keeps state order");
        c.expectThrows(UnsupportedOperationException.class, () -> packet.states().clear(), "stagger packet snapshot immutable");
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buffer);
            StaggerSyncPacket decoded = StaggerSyncPacket.decode(buffer);
            c.equal(77, decoded.entityId(), "stagger packet roundtrip entity id");
            c.equal(list, decoded.states(), "stagger packet roundtrip preserves all fields and order");
            c.equal(0, buffer.readableBytes(), "stagger packet decode consumes all bytes");
        } finally {
            buffer.release();
        }
        StaggerSyncPacket empty = new StaggerSyncPacket(9, List.of());
        FriendlyByteBuf emptyBuffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            empty.encode(emptyBuffer);
            StaggerSyncPacket decodedEmpty = StaggerSyncPacket.decode(emptyBuffer);
            c.equal(List.of(), decodedEmpty.states(), "empty stagger snapshot roundtrip");
        } finally {
            emptyBuffer.release();
        }
        FriendlyByteBuf oversized = new FriendlyByteBuf(Unpooled.buffer());
        try {
            oversized.writeVarInt(1);
            oversized.writeVarInt(StaggerSyncPacket.MAX_STATES + 1);
            c.expectThrows(IllegalArgumentException.class, () -> StaggerSyncPacket.decode(oversized), "stagger packet rejects oversized count");
        } finally {
            oversized.release();
        }
        FriendlyByteBuf badLevel = new FriendlyByteBuf(Unpooled.buffer());
        try {
            badLevel.writeVarInt(1);
            badLevel.writeVarInt(1);
            badLevel.writeResourceLocation(high.typeId());
            badLevel.writeVarInt(0);
            badLevel.writeVarInt(99);
            c.expectThrows(IllegalArgumentException.class, () -> StaggerSyncPacket.decode(badLevel), "stagger packet rejects invalid level ordinal");
        } finally {
            badLevel.release();
        }
        StaggerClientCache.clearAll();
        StaggerClientCache.replace(55, list);
        c.equal(list, StaggerClientCache.snapshot(55), "client cache stores complete server snapshot");
        c.equal(high, StaggerClientCache.dominant(55).orElseThrow(), "client cache dominant is highest priority entry first");
        c.equal(Set.of(55), StaggerClientCache.trackedEntityIds(), "client cache tracks populated entity ids");
        StaggerClientCache.tickCountdown();
        List<StaggerState> afterOne = StaggerClientCache.snapshot(55);
        c.equal(14, afterOne.get(0).remainingTicks(), "client countdown decrements first entry");
        c.equal(7, afterOne.get(1).remainingTicks(), "client countdown decrements all entries independently");
        for (int tick = 0; tick < 7; tick++) {
            StaggerClientCache.tickCountdown();
        }
        c.equal(1, StaggerClientCache.snapshot(55).size(), "client countdown removes expired lower entry");
        c.equal(high.typeId(), StaggerClientCache.dominant(55).orElseThrow().typeId(), "client dominant stays high entry");
        StaggerClientCache.replace(55, List.of());
        c.check(!StaggerClientCache.dominant(55).isPresent(), "empty snapshot clears client cache entry");
        StaggerClientCache.replace(56, List.of(low.withRemaining(1)));
        StaggerClientCache.tickCountdown();
        c.equal(List.of(), StaggerClientCache.snapshot(56), "client countdown removes final entry at zero");
        c.equal(Set.of(), StaggerClientCache.trackedEntityIds(), "client cache removes empty entities from tracking");
        StaggerClientCache.replace(57, List.of(low));
        StaggerClientCache.removeEntity(57);
        c.equal(List.of(), StaggerClientCache.snapshot(57), "client cache removeEntity clears target");
        StaggerClientCache.replace(58, List.of(low));
        StaggerClientCache.clearAll();
        c.equal(List.of(), StaggerClientCache.snapshot(58), "client cache clearAll clears everything");
    }
}