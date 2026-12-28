package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import top.matcha.somatics.api.CheckSupport;

/**
 * 伤害通道注册表与受击数据模型的自检用例.
 */
public final class DamageChannelChecks {

    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    private DamageChannelChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        registryRules(c);
        channelDefinitionRules(c);
        channelEntryRules(c);
        impactAndHitContextRules(c);
        deflectionRules(c);
        packetRules(c);
        return c.count();
    }

    private static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path + "_" + SEQUENCE.incrementAndGet());
    }

    private static ResourceLocation tag() {
        return id("somatics_core", "check_tag");
    }

    private static void registryRules(CheckSupport c) {
        Map<ResourceLocation, DamageChannelDefinition> builtIns = DamageChannelRegistry.getAll();
        c.equal(9, builtIns.size(), "registry must expose exactly 9 built-in channels initially");
        expectBuiltIn(c, DamageChannelRegistry.SLASH, "motion_value", "slash", DamageChannelKind.PHYSICAL);
        expectBuiltIn(c, DamageChannelRegistry.BLUNT, "motion_value", "blunt", DamageChannelKind.PHYSICAL);
        expectBuiltIn(c, DamageChannelRegistry.PROJECTILE, "motion_value", "projectile", DamageChannelKind.PHYSICAL);
        expectBuiltIn(c, DamageChannelRegistry.GENERIC_PHYSICAL, "somatics_core", "generic_physical", DamageChannelKind.PHYSICAL);
        expectBuiltIn(c, DamageChannelRegistry.FIRE, "somatics_core", "fire", DamageChannelKind.ELEMENTAL);
        expectBuiltIn(c, DamageChannelRegistry.WATER, "somatics_core", "water", DamageChannelKind.ELEMENTAL);
        expectBuiltIn(c, DamageChannelRegistry.THUNDER, "somatics_core", "thunder", DamageChannelKind.ELEMENTAL);
        expectBuiltIn(c, DamageChannelRegistry.ICE, "somatics_core", "ice", DamageChannelKind.ELEMENTAL);
        expectBuiltIn(c, DamageChannelRegistry.DRAGON, "somatics_core", "dragon", DamageChannelKind.ELEMENTAL);
        c.check(DamageChannelRegistry.get(DamageChannelRegistry.FIRE).orElseThrow().elementId()
                .equals(DamageChannelRegistry.FIRE), "built-in fire element id must equal its channel id");
        c.check(DamageChannelRegistry.get(DamageChannelRegistry.SLASH).orElseThrow().elementId() == null,
                "built-in physical channel must have no element id");

        ResourceLocation customId = id("somatics_core", "check_physical_channel");
        DamageChannelDefinition custom = new DamageChannelDefinition(customId, DamageChannelKind.PHYSICAL, null);
        DamageChannelRegistry.register(customId, custom);
        c.check(DamageChannelRegistry.isRegistered(customId), "custom channel must be registered");
        c.equal(custom, DamageChannelRegistry.get(customId).orElseThrow(), "custom channel must be readable");
        c.equal(10, DamageChannelRegistry.getAll().size(), "custom channel must appear in snapshot");
        c.equal(DamageChannelRegistry.SLASH, DamageChannelRegistry.getAll().keySet().iterator().next(),
                "built-in channels must stay at the front of snapshot order");
        c.expectThrows(UnsupportedOperationException.class,
                () -> DamageChannelRegistry.getAll().clear(), "getAll snapshot must be unmodifiable");
        c.expectThrows(IllegalStateException.class,
                () -> DamageChannelRegistry.register(customId, custom), "duplicate custom channel must be rejected");
        c.expectThrows(IllegalStateException.class,
                () -> DamageChannelRegistry.register(DamageChannelRegistry.SLASH,
                        new DamageChannelDefinition(DamageChannelRegistry.SLASH, DamageChannelKind.PHYSICAL, null)),
                "re-registering a built-in channel must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> DamageChannelRegistry.register(id("somatics_core", "mismatch"), custom),
                "definition id must match register key");
        c.expectThrows(NullPointerException.class,
                () -> DamageChannelRegistry.register(null, custom), "null channel id must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> DamageChannelRegistry.register(id("somatics_core", "null_def"), null),
                "null channel definition must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> DamageChannelRegistry.get(null), "null channel lookup must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> DamageChannelRegistry.isRegistered(null), "null channel registration check must be rejected");
        c.check(!DamageChannelRegistry.isRegistered(id("somatics_core", "missing_channel")),
                "unknown channel must not be reported as registered");
        c.check(DamageChannelRegistry.get(id("somatics_core", "missing_channel")).isEmpty(),
                "unknown channel lookup must be empty");
    }

    private static void expectBuiltIn(CheckSupport c, ResourceLocation constant, String namespace, String path,
                                      DamageChannelKind kind) {
        DamageChannelDefinition definition = DamageChannelRegistry.get(constant).orElseThrow();
        c.equal(constant, definition.id(), "built-in channel id " + namespace + ":" + path);
        c.equal(namespace, definition.id().getNamespace(), "built-in channel namespace " + path);
        c.equal(path, definition.id().getPath(), "built-in channel path " + path);
        c.equal(kind, definition.kind(), "built-in channel kind " + path);
    }

    private static void channelDefinitionRules(CheckSupport c) {
        ResourceLocation id = id("somatics_core", "check_definition");
        c.expectThrows(NullPointerException.class,
                () -> new DamageChannelDefinition(null, DamageChannelKind.PHYSICAL, null),
                "null definition id must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> new DamageChannelDefinition(id, null, null), "null channel kind must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamageChannelDefinition(id, DamageChannelKind.PHYSICAL, id),
                "physical channel with element id must be rejected");
        DamageChannelDefinition elementalWithoutElement = new DamageChannelDefinition(id, DamageChannelKind.ELEMENTAL, null);
        c.check(elementalWithoutElement.elementId() == null, "elemental definition may defer element id to entries");
        ResourceLocation element = id("somatics_core", "check_element");
        DamageChannelDefinition elementalWithElement = new DamageChannelDefinition(id, DamageChannelKind.ELEMENTAL, element);
        c.equal(element, elementalWithElement.elementId(), "elemental definition must keep element id");
    }

    private static void channelEntryRules(CheckSupport c) {
        ResourceLocation damageTag = tag();
        ResourceLocation customPhysical = id("somatics_core", "check_entry_physical");
        DamageChannelRegistry.register(customPhysical, new DamageChannelDefinition(customPhysical, DamageChannelKind.PHYSICAL, null));
        ResourceLocation customElemental = id("somatics_core", "check_entry_elemental");
        DamageChannelRegistry.register(customElemental, new DamageChannelDefinition(customElemental, DamageChannelKind.ELEMENTAL, null));
        ResourceLocation customElement = id("somatics_core", "check_element_ref");
        ResourceLocation customElementalWithDefault = id("somatics_core", "check_entry_elemental_default");
        DamageChannelRegistry.register(customElementalWithDefault,
                new DamageChannelDefinition(customElementalWithDefault, DamageChannelKind.ELEMENTAL, customElement));

        DamageChannelEntry slash = new DamageChannelEntry(DamageChannelRegistry.SLASH, 0.0F, damageTag, null, Set.of());
        c.equal(DamageChannelRegistry.SLASH, slash.channelId(), "entry channel id");
        c.equal(0.0F, slash.rawDamage(), "zero raw damage must be accepted");
        c.equal(damageTag, slash.damageTypeTag(), "entry damage type tag");
        c.check(slash.flags().isEmpty(), "empty flags must stay empty");
        c.check(slash.effectiveElementId() == null, "physical entry effective element must be null");
        DamageChannelEntry fire = new DamageChannelEntry(DamageChannelRegistry.FIRE, 12.5F, damageTag, null, Set.of());
        c.equal(DamageChannelRegistry.FIRE, fire.effectiveElementId(), "elemental entry must use definition element id");
        DamageChannelEntry fireOverride = new DamageChannelEntry(DamageChannelRegistry.FIRE, 5.0F, damageTag,
                customElement, Set.of(DamageFlag.IGNORE_RESISTANCE));
        c.equal(customElement, fireOverride.effectiveElementId(), "entry element id must override definition element id");
        DamageChannelEntry deferredElement = new DamageChannelEntry(customElemental, 7.0F, damageTag, customElement, Set.of());
        c.equal(customElement, deferredElement.effectiveElementId(), "entry must supply deferred element id");
        DamageChannelEntry defaultElement = new DamageChannelEntry(customElementalWithDefault, 7.0F, damageTag, null, Set.of());
        c.equal(customElement, defaultElement.effectiveElementId(), "elemental entry must inherit definition element id");
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamageChannelEntry(customElemental, 7.0F, damageTag, null, Set.of()),
                "elemental entry without any element id must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamageChannelEntry(customPhysical, 7.0F, damageTag, customElement, Set.of()),
                "physical entry with element id must be rejected");
        ResourceLocation unregistered = id("somatics_core", "unregistered_channel");
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamageChannelEntry(unregistered, 1.0F, damageTag, null, Set.of()),
                "unregistered channel in entry must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> new DamageChannelEntry(null, 1.0F, damageTag, null, Set.of()), "null entry channel must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> new DamageChannelEntry(DamageChannelRegistry.SLASH, 1.0F, null, null, Set.of()),
                "null damage type tag must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> new DamageChannelEntry(DamageChannelRegistry.SLASH, 1.0F, damageTag, null, null),
                "null flags must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamageChannelEntry(DamageChannelRegistry.SLASH, Float.NaN, damageTag, null, Set.of()),
                "NaN raw damage must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamageChannelEntry(DamageChannelRegistry.SLASH, Float.POSITIVE_INFINITY, damageTag, null, Set.of()),
                "infinite raw damage must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamageChannelEntry(DamageChannelRegistry.SLASH, -0.1F, damageTag, null, Set.of()),
                "negative raw damage must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamageChannelEntry(DamageChannelRegistry.SLASH, 1.0F, damageTag, null,
                        Set.of(DamageFlag.FIXED, DamageFlag.PERCENT_MAX_HEALTH)),
                "FIXED and PERCENT_MAX_HEALTH must be mutually exclusive");
        EnumSet<DamageFlag> sourceFlags = EnumSet.of(DamageFlag.FIXED);
        DamageChannelEntry fixedEntry = new DamageChannelEntry(DamageChannelRegistry.SLASH, 10.0F, damageTag, null, sourceFlags);
        sourceFlags.add(DamageFlag.IGNORE_SHIELD);
        c.check(fixedEntry.flags().contains(DamageFlag.FIXED), "entry must keep its flags");
        c.check(!fixedEntry.flags().contains(DamageFlag.IGNORE_SHIELD), "entry flags must be defensively copied");
        c.expectThrows(UnsupportedOperationException.class,
                () -> fixedEntry.flags().add(DamageFlag.IGNORE_HITZONE), "entry flags must be unmodifiable");
        Set<DamageFlag> withNull = new java.util.HashSet<>();
        withNull.add(null);
        c.expectThrows(NullPointerException.class,
                () -> new DamageChannelEntry(DamageChannelRegistry.SLASH, 1.0F, damageTag, null, withNull),
                "null damage flag must be rejected");
        DamageChannelEntry allFlags = new DamageChannelEntry(DamageChannelRegistry.SLASH, 1.0F, damageTag, null,
                Set.of(DamageFlag.IGNORE_HITZONE, DamageFlag.IGNORE_DEFENSE, DamageFlag.IGNORE_RESISTANCE,
                        DamageFlag.IGNORE_SHIELD, DamageFlag.FIXED));
        c.equal(5, allFlags.flags().size(), "orthogonal flags must be preserved");
        DamageChannelEntry percent = new DamageChannelEntry(DamageChannelRegistry.DRAGON, 5.0F, damageTag, null,
                Set.of(DamageFlag.PERCENT_MAX_HEALTH));
        c.check(percent.flags().contains(DamageFlag.PERCENT_MAX_HEALTH), "percent max health flag must be accepted");
    }

    private static void impactAndHitContextRules(CheckSupport c) {
        ImpactSpec impact = new ImpactSpec(ImpactLevel.KNOCKDOWN, 20, new Vec3(0.5D, 0.25D, -0.5D));
        c.equal(ImpactLevel.KNOCKDOWN, impact.level(), "impact level");
        c.equal(20, impact.staggerTicks(), "impact stagger ticks");
        c.equal(0.5D, impact.knockback().x(), "impact knockback");
        c.equal(0, new ImpactSpec(ImpactLevel.INTERRUPT, 0, Vec3.ZERO).staggerTicks(), "zero stagger ticks accepted");
        c.equal(5, ImpactLevel.values().length, "there must be exactly five impact levels");
        c.equal(ImpactLevel.INTERRUPT, ImpactLevel.values()[0], "impact level order starts at INTERRUPT");
        c.equal(ImpactLevel.LAUNCH, ImpactLevel.values()[4], "impact level order ends at LAUNCH");
        c.expectThrows(NullPointerException.class,
                () -> new ImpactSpec(null, 10, Vec3.ZERO), "null impact level must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new ImpactSpec(ImpactLevel.STAGGER, -1, Vec3.ZERO), "negative stagger ticks must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> new ImpactSpec(ImpactLevel.STAGGER, 1, null), "null knockback must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new ImpactSpec(ImpactLevel.STAGGER, 1, new Vec3(Double.NaN, 0, 0)),
                "non-finite knockback must be rejected");

        HitContext context = new HitContext(new Vec3(1.0D, 2.0D, 3.0D), null, 2.5F, 30.0F);
        c.equal(2.5F, context.distance(), "hit context distance");
        c.equal(30.0F, context.angle(), "hit context angle");
        c.check(context.sourcePosition() == null, "hit context source position may be null");
        c.equal(0.0F, new HitContext(Vec3.ZERO, Vec3.ZERO, 0.0F, -180.0F).distance(), "hit context zero distance accepted");
        c.expectThrows(NullPointerException.class,
                () -> new HitContext(null, null, 1.0F, 0.0F), "null hit position must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new HitContext(new Vec3(Double.POSITIVE_INFINITY, 0, 0), null, 1.0F, 0.0F),
                "non-finite hit position must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new HitContext(Vec3.ZERO, new Vec3(0, Double.NaN, 0), 1.0F, 0.0F),
                "non-finite source position must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new HitContext(Vec3.ZERO, null, -0.1F, 0.0F), "negative hit distance must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new HitContext(Vec3.ZERO, null, Float.NaN, 0.0F), "NaN hit distance must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new HitContext(Vec3.ZERO, null, 1.0F, Float.POSITIVE_INFINITY),
                "infinite hit angle must be rejected");
    }

    private static void deflectionRules(CheckSupport c) {
        DeflectionSpec spec = new DeflectionSpec(3, false);
        c.equal(3, spec.sharpnessTier(), "deflection sharpness tier");
        c.check(!spec.ignoreDeflection(), "deflection ignore flag must keep false");
        c.check(new DeflectionSpec(0, true).ignoreDeflection(), "deflection ignore flag must keep true");
        c.expectThrows(IllegalArgumentException.class,
                () -> new DeflectionSpec(-1, false), "negative sharpness tier must be rejected");
    }

    private static void packetRules(CheckSupport c) {
        ResourceLocation damageTag = tag();
        DamageChannelEntry slash = new DamageChannelEntry(DamageChannelRegistry.SLASH, 20.0F, damageTag, null, Set.of());
        DamageChannelEntry fire = new DamageChannelEntry(DamageChannelRegistry.FIRE, 5.0F, damageTag, null, Set.of());
        List<DamageChannelEntry> sourceChannels = new ArrayList<>();
        sourceChannels.add(slash);
        DamagePacket simple = DamagePacket.of(null, null, sourceChannels, null);
        sourceChannels.add(fire);
        c.equal(1, simple.channels().size(), "packet channels must be defensively copied");
        c.equal(List.of(slash), simple.channels(), "packet must keep channel order");
        c.check(simple.source() == null && simple.attacker() == null, "packet entities may be null");
        c.check(simple.impact() == null && simple.hitContext() == null && simple.deflection() == null,
                "optional packet parts may be null");
        c.check(simple.dedupeKey() == null, "dedupe key may be null");
        c.check(simple.accumulation().isEmpty(), "simplified packet must have empty accumulation");
        c.expectThrows(UnsupportedOperationException.class,
                () -> simple.channels().add(fire), "packet channel list must be unmodifiable");

        Map<ResourceLocation, Float> sourceAccumulation = new HashMap<>();
        ResourceLocation poison = id("somatics_core", "check_poison");
        sourceAccumulation.put(poison, 12.5F);
        DamagePacket full = new DamagePacket(null, null, List.of(slash, fire),
                new ImpactSpec(ImpactLevel.STAGGER, 10, Vec3.ZERO), sourceAccumulation,
                new HitContext(Vec3.ZERO, null, 1.0F, 0.0F), new DeflectionSpec(2, false), new Object());
        sourceAccumulation.put(id("somatics_core", "check_blaze"), 3.0F);
        c.equal(12.5F, full.accumulation().get(poison), "accumulation map must be defensively copied");
        c.equal(1, full.accumulation().size(), "later source mutations must not affect packet");
        c.expectThrows(UnsupportedOperationException.class,
                () -> full.accumulation().put(poison, 0.0F), "accumulation map must be unmodifiable");
        c.equal(2, full.channels().size(), "multi-channel packet must keep all channels");
        c.check(full.impact() != null && full.hitContext() != null && full.deflection() != null
                && full.dedupeKey() != null, "optional packet parts must be retained");
        c.equal(0.0F, new DamagePacket(null, null, List.of(slash), null, Map.of(poison, 0.0F), null, null, null)
                .accumulation().get(poison), "zero accumulation value must be accepted");

        c.expectThrows(NullPointerException.class,
                () -> new DamagePacket(null, null, null, null, Map.of(), null, null, null),
                "null channels list must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamagePacket(null, null, List.of(), null, Map.of(), null, null, null),
                "empty channels list must be rejected");
        List<DamageChannelEntry> withNullEntry = new ArrayList<>();
        withNullEntry.add(null);
        c.expectThrows(NullPointerException.class,
                () -> new DamagePacket(null, null, withNullEntry, null, Map.of(), null, null, null),
                "null channel entry must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamagePacket(null, null, List.of(slash, slash), null, Map.of(), null, null, null),
                "duplicate channel id in a packet must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> new DamagePacket(null, null, List.of(slash), null, null, null, null, null),
                "null accumulation map must be rejected");
        Map<ResourceLocation, Float> negativeAccumulation = new HashMap<>();
        negativeAccumulation.put(poison, -1.0F);
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamagePacket(null, null, List.of(slash), null, negativeAccumulation, null, null, null),
                "negative accumulation must be rejected");
        Map<ResourceLocation, Float> nanAccumulation = new HashMap<>();
        nanAccumulation.put(poison, Float.NaN);
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamagePacket(null, null, List.of(slash), null, nanAccumulation, null, null, null),
                "NaN accumulation must be rejected");
        Map<ResourceLocation, Float> infiniteAccumulation = new HashMap<>();
        infiniteAccumulation.put(poison, Float.POSITIVE_INFINITY);
        c.expectThrows(IllegalArgumentException.class,
                () -> new DamagePacket(null, null, List.of(slash), null, infiniteAccumulation, null, null, null),
                "infinite accumulation must be rejected");
        Map<ResourceLocation, Float> nullValueAccumulation = new HashMap<>();
        nullValueAccumulation.put(poison, null);
        c.expectThrows(NullPointerException.class,
                () -> new DamagePacket(null, null, List.of(slash), null, nullValueAccumulation, null, null, null),
                "null accumulation value must be rejected");
        Map<ResourceLocation, Float> nullKeyAccumulation = new HashMap<>();
        nullKeyAccumulation.put(null, 1.0F);
        c.expectThrows(NullPointerException.class,
                () -> new DamagePacket(null, null, List.of(slash), null, nullKeyAccumulation, null, null, null),
                "null accumulation key must be rejected");
    }
}
