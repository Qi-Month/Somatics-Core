package top.matcha.somatics.api.shield;

import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.damage.AttackForm;
import top.matcha.somatics.api.damage.DamageChannelEntry;
import top.matcha.somatics.api.damage.DamageChannelKind;
import top.matcha.somatics.api.damage.DamageChannelRegistry;
import top.matcha.somatics.api.damage.DamageFlag;
import top.matcha.somatics.api.damage.DamagePacket;

/**
 * 护盾子系统的纯 Java 自检：规格, 筛选条件, 攻击形态扩展, 免伤判定与耐久扣除.
 */
public final class ShieldChecks {

    private static final ResourceLocation CHECK = ResourceLocation.fromNamespaceAndPath("somatics_check", "shield_source");
    private static final ResourceLocation ARROW = ResourceLocation.fromNamespaceAndPath("somatics_check", "arrow");
    private static final ResourceLocation BULLET = ResourceLocation.fromNamespaceAndPath("somatics_check", "bullet");
    private static final ResourceLocation PIERCE = ResourceLocation.fromNamespaceAndPath("somatics_check", "pierce");
    private static final double TOLERANCE = 1.0E-9D;

    private ShieldChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        specAndStateRules(c);
        filterRules(c);
        packetRules(c);
        immunityResolutionRules(c);
        durabilityResolutionRules(c);
        resultValidationRules(c);
        return c.count();
    }

    private static ResourceLocation source(String name) {
        return ResourceLocation.fromNamespaceAndPath("somatics_check", "shield_" + name);
    }

    private static Set<DamageFlag> flags(DamageFlag... flags) {
        Set<DamageFlag> set = EnumSet.noneOf(DamageFlag.class);
        for (DamageFlag flag : flags) {
            set.add(flag);
        }
        return set;
    }

    private static DamageChannelEntry slash(float raw, DamageFlag... flags) {
        return new DamageChannelEntry(DamageChannelRegistry.SLASH, raw, DamageChannelRegistry.SLASH, null, flags(flags));
    }

    private static DamageChannelEntry blunt(float raw, DamageFlag... flags) {
        return new DamageChannelEntry(DamageChannelRegistry.BLUNT, raw, DamageChannelRegistry.BLUNT, null, flags(flags));
    }

    private static DamageChannelEntry fire(float raw, DamageFlag... flags) {
        return new DamageChannelEntry(DamageChannelRegistry.FIRE, raw, DamageChannelRegistry.FIRE, null, flags(flags));
    }

    private static DamageChannelEntry water(float raw, DamageFlag... flags) {
        return new DamageChannelEntry(DamageChannelRegistry.WATER, raw, DamageChannelRegistry.WATER, null, flags(flags));
    }

    private static ShieldPositioner positioner(int boxes) {
        return (host, partialTick) -> new AABB[boxes];
    }

    private static DurabilityShieldSpec durabilitySpec(String name, int duration, double maxDurability, int boxes) {
        return new DurabilityShieldSpec(source(name), duration, maxDurability, boxes, positioner(boxes));
    }

    private static DurabilityShieldState durabilityState(double maxDurability, double remaining) {
        DurabilityShieldSpec spec = durabilitySpec("state", -1, maxDurability, 1);
        return new DurabilityShieldState(spec, -1, remaining);
    }

    private static DamagePacket melee(DamageChannelEntry... entries) {
        return DamagePacket.of(null, null, List.of(entries), null);
    }

    private static DamagePacket projectile(Set<ResourceLocation> traits, DamageChannelEntry... entries) {
        return DamagePacket.of(null, null, List.of(entries), null, AttackForm.PROJECTILE, traits);
    }

    private static ShieldFilter filter(Set<ResourceLocation> channels, Set<DamageChannelKind> kinds,
                                       Set<ResourceLocation> elements, Set<ResourceLocation> damageTypeTags,
                                       Set<AttackForm> attackForms, Set<ResourceLocation> attackTraits) {
        return new ShieldFilter(channels, kinds, elements, damageTypeTags, attackForms, attackTraits);
    }

    private static void near(CheckSupport c, double expected, double actual, String message) {
        c.check(Double.isFinite(actual) && Math.abs(expected - actual) <= TOLERANCE,
                message + ": expected " + expected + " but was " + actual);
    }

    private static void specAndStateRules(CheckSupport c) {
        c.equal(2, ShieldType.values().length, "shield type enum has exactly two values (projectile deflection merged into immunity)");
        c.equal(2, ProjectileDisposition.values().length, "projectile disposition has KILL and DROP");
        c.check(ProjectileDisposition.KILL != null && ProjectileDisposition.DROP != null, "both projectile dispositions exist");

        ImmunityShieldSpec immunity = new ImmunityShieldSpec(source("imm"), ShieldFilter.ALL, 20, ProjectileDisposition.KILL);
        c.equal(ShieldType.IMMUNITY, immunity.type(), "immunity spec reports IMMUNITY type");
        c.equal(source("imm"), immunity.sourceId(), "immunity spec keeps source id");
        c.equal(ShieldFilter.ALL, immunity.filter(), "immunity spec keeps filter");
        c.equal(20, immunity.durationTicks(), "immunity spec keeps duration");
        c.equal(ProjectileDisposition.KILL, immunity.projectileDisposition(), "immunity spec keeps disposition");

        c.expectThrows(NullPointerException.class, () -> {
            new ImmunityShieldSpec(null, ShieldFilter.ALL, 1, ProjectileDisposition.KILL);
        }, "immunity spec rejects null source");
        c.expectThrows(NullPointerException.class, () -> {
            new ImmunityShieldSpec(source("imm"), null, 1, ProjectileDisposition.KILL);
        }, "immunity spec rejects null filter");
        c.expectThrows(NullPointerException.class, () -> {
            new ImmunityShieldSpec(source("imm"), ShieldFilter.ALL, 1, null);
        }, "immunity spec rejects null disposition");

        DurabilityShieldSpec durability = durabilitySpec("dur", 5, 180.5D, 3);
        c.equal(ShieldType.DURABILITY, durability.type(), "durability spec reports DURABILITY type");
        c.equal(source("dur"), durability.sourceId(), "durability spec keeps source id");
        c.equal(5, durability.durationTicks(), "durability spec keeps duration");
        near(c, 180.5D, durability.maxDurability(), "durability spec keeps max durability");
        c.equal(3, durability.boxCount(), "durability spec keeps box count");
        c.check(durability.positioner() != null, "durability spec keeps positioner");

        c.expectThrows(NullPointerException.class, () -> {
            new DurabilityShieldSpec(null, -1, 100.0D, 1, positioner(1));
        }, "durability spec rejects null source");
        c.expectThrows(NullPointerException.class, () -> {
            new DurabilityShieldSpec(source("dur"), -1, 100.0D, 1, null);
        }, "durability spec rejects null positioner");
        c.expectThrows(IllegalArgumentException.class, () -> {
            durabilitySpec("zero", -1, 0.0D, 1);
        }, "durability spec rejects zero max durability");
        c.expectThrows(IllegalArgumentException.class, () -> {
            durabilitySpec("negative", -1, -1.0D, 1);
        }, "durability spec rejects negative max durability");
        c.expectThrows(IllegalArgumentException.class, () -> {
            durabilitySpec("nan", -1, Double.NaN, 1);
        }, "durability spec rejects NaN max durability");
        c.expectThrows(IllegalArgumentException.class, () -> {
            durabilitySpec("infinite", -1, Double.POSITIVE_INFINITY, 1);
        }, "durability spec rejects infinite max durability");
        c.expectThrows(IllegalArgumentException.class, () -> {
            durabilitySpec("no_box", -1, 100.0D, 0);
        }, "durability spec rejects zero collision boxes");
        c.expectThrows(IllegalArgumentException.class, () -> {
            durabilitySpec("negative_box", -1, 100.0D, -2);
        }, "durability spec rejects negative collision box count");

        ImmunityShieldState immunityState = new ImmunityShieldState(immunity, 20);
        c.equal(ShieldType.IMMUNITY, immunityState.type(), "immunity state exposes type");
        c.equal(source("imm"), immunityState.sourceId(), "immunity state exposes source");
        c.equal(20, immunityState.remainingTicks(), "immunity state keeps remaining ticks");
        c.expectThrows(NullPointerException.class, () -> {
            new ImmunityShieldState(null, 1);
        }, "immunity state rejects null spec");
        DurabilityShieldState durabilityState = new DurabilityShieldState(durability, 5, 180.5D);
        c.equal(ShieldType.DURABILITY, durabilityState.type(), "durability state exposes type");
        c.equal(source("dur"), durabilityState.sourceId(), "durability state exposes source");
        c.equal(5, durabilityState.remainingTicks(), "durability state keeps remaining ticks");
        near(c, 180.5D, durabilityState.remainingDurability(), "durability state keeps remaining durability");
        c.expectThrows(NullPointerException.class, () -> {
            new DurabilityShieldState(null, 1, 10.0D);
        }, "durability state rejects null spec");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DurabilityShieldState(durability, 1, -0.1D);
        }, "durability state rejects negative remaining durability");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DurabilityShieldState(durability, 1, Double.NaN);
        }, "durability state rejects NaN remaining durability");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DurabilityShieldState(durability, 1, 180.6D);
        }, "durability state rejects remaining durability above max");
        DurabilityShieldState zeroRemaining = new DurabilityShieldState(durability, 1, 0.0D);
        near(c, 0.0D, zeroRemaining.remainingDurability(), "durability state may snapshot zero remaining before removal");
    }

    private static void filterRules(CheckSupport c) {
        DamagePacket physical = melee(slash(10.0F));
        DamagePacket elemental = melee(fire(10.0F));
        DamagePacket fireArrow = projectile(Set.of(ARROW), fire(10.0F));
        DamagePacket physicalArrow = projectile(Set.of(ARROW), slash(10.0F));
        DamagePacket physicalBullet = projectile(Set.of(BULLET), slash(10.0F));

        c.check(ShieldFilter.ALL.matches(physical), "ALL filter matches physical melee");
        c.check(ShieldFilter.ALL.matches(fireArrow), "ALL filter matches projectile with traits");
        c.check(ShieldFilter.ALL.matches(projectile(Set.of(), slash(10.0F))), "ALL filter matches projectile without traits");

        ShieldFilter byChannel = filter(Set.of(DamageChannelRegistry.FIRE), Set.of(), Set.of(), Set.of(), Set.of(), Set.of());
        c.check(byChannel.matches(elemental), "channel filter matches fire channel");
        c.check(!byChannel.matches(physical), "channel filter rejects slash channel");
        c.check(byChannel.matches(melee(slash(10.0F), fire(10.0F))), "any matching channel makes the whole hit match");
        c.check(!byChannel.matches(melee(slash(10.0F), water(10.0F))), "multi-channel without fire does not match");

        ShieldFilter elementalKind = filter(Set.of(), Set.of(DamageChannelKind.ELEMENTAL), Set.of(), Set.of(), Set.of(), Set.of());
        c.check(elementalKind.matches(elemental), "ELEMENTAL kind filter matches fire");
        c.check(!elementalKind.matches(physical), "ELEMENTAL kind filter rejects slash");
        ShieldFilter physicalKind = filter(Set.of(), Set.of(DamageChannelKind.PHYSICAL), Set.of(), Set.of(), Set.of(), Set.of());
        c.check(physicalKind.matches(physical), "PHYSICAL kind filter matches slash");
        c.check(!physicalKind.matches(elemental), "PHYSICAL kind filter rejects fire");
        ShieldFilter bothKinds = filter(Set.of(), Set.of(DamageChannelKind.PHYSICAL, DamageChannelKind.ELEMENTAL), Set.of(), Set.of(), Set.of(), Set.of());
        c.check(bothKinds.matches(physical) && bothKinds.matches(elemental), "both kinds filter matches both channel kinds");

        ShieldFilter byElement = filter(Set.of(), Set.of(), Set.of(DamageChannelRegistry.FIRE), Set.of(), Set.of(), Set.of());
        c.check(byElement.matches(elemental), "element filter matches fire element");
        c.check(!byElement.matches(physical), "element filter rejects physical channel without element");
        DamageChannelEntry overriddenElement = new DamageChannelEntry(DamageChannelRegistry.FIRE, 10.0F,
                DamageChannelRegistry.FIRE, DamageChannelRegistry.WATER, Set.of());
        ShieldFilter waterElement = filter(Set.of(), Set.of(), Set.of(DamageChannelRegistry.WATER), Set.of(), Set.of(), Set.of());
        c.check(waterElement.matches(melee(overriddenElement)), "element filter uses entry effectiveElementId override");
        c.check(!byElement.matches(melee(overriddenElement)), "element filter rejects overridden fire entry when asking fire");

        DamageChannelEntry taggedSlash = new DamageChannelEntry(DamageChannelRegistry.SLASH, 10.0F,
                DamageChannelRegistry.FIRE, null, Set.of());
        ShieldFilter byTag = filter(Set.of(), Set.of(), Set.of(), Set.of(DamageChannelRegistry.FIRE), Set.of(), Set.of());
        c.check(byTag.matches(melee(taggedSlash)), "damageTypeTags filter matches entry damageTypeTag");
        c.check(!byTag.matches(physical), "damageTypeTags filter rejects other tag");

        ShieldFilter projectileOnly = filter(Set.of(), Set.of(), Set.of(), Set.of(), Set.of(AttackForm.PROJECTILE), Set.of());
        c.check(projectileOnly.matches(physicalArrow), "attackForms PROJECTILE matches projectile packet");
        c.check(projectileOnly.matches(fireArrow), "attackForms PROJECTILE matches elemental projectile");
        c.check(!projectileOnly.matches(physical), "attackForms PROJECTILE rejects UNSPECIFIED form");
        c.check(!projectileOnly.matches(DamagePacket.of(null, null, List.of(slash(1.0F)), null, AttackForm.MELEE, Set.of())),
                "attackForms PROJECTILE rejects MELEE form");

        ShieldFilter arrowOnly = filter(Set.of(), Set.of(), Set.of(), Set.of(), Set.of(AttackForm.PROJECTILE), Set.of(ARROW));
        c.check(arrowOnly.matches(physicalArrow), "attackTraits filter matches arrow projectile");
        c.check(!arrowOnly.matches(physicalBullet), "attackTraits filter rejects bullet projectile");
        c.check(arrowOnly.matches(projectile(Set.of(BULLET, ARROW, PIERCE), slash(1.0F))), "attackTraits uses any-of among filter traits");
        ShieldFilter arrowOrBullet = filter(Set.of(), Set.of(), Set.of(), Set.of(), Set.of(AttackForm.PROJECTILE), Set.of(ARROW, BULLET));
        c.check(arrowOrBullet.matches(physicalBullet), "attackTraits set any-of matches bullet");
        c.check(!arrowOnly.matches(physical), "attackTraits filter rejects hit without traits");

        ShieldFilter combined = filter(Set.of(DamageChannelRegistry.FIRE), Set.of(), Set.of(),
                Set.of(), Set.of(AttackForm.PROJECTILE), Set.of(ARROW));
        c.check(combined.matches(fireArrow), "combined filter matches all criteria");
        c.check(!combined.matches(projectile(Set.of(ARROW), slash(10.0F))), "combined filter rejects wrong channel");
        c.check(combined.matches(projectile(Set.of(ARROW), fire(10.0F))), "combined filter accepts fire arrow with arrow trait");
        c.check(!combined.matches(DamagePacket.of(null, null, List.of(fire(1.0F)), null, AttackForm.MELEE, Set.of(ARROW))),
                "combined filter rejects wrong attack form");

        Set<ResourceLocation> mutableChannels = new LinkedHashSet<>(Set.of(DamageChannelRegistry.SLASH));
        ShieldFilter copied = filter(mutableChannels, Set.of(), Set.of(), Set.of(), Set.of(), Set.of());
        mutableChannels.clear();
        c.check(copied.channels().size() == 1 && copied.channels().contains(DamageChannelRegistry.SLASH),
                "filter defensively copies mutable id set");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            copied.channels().add(DamageChannelRegistry.FIRE);
        }, "filter channel set is immutable");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            copied.attackTraits().add(ARROW);
        }, "filter trait set is immutable");
        Set<DamageChannelKind> nullKinds = new LinkedHashSet<>();
        nullKinds.add(null);
        c.expectThrows(NullPointerException.class, () -> {
            filter(Set.of(), nullKinds, Set.of(), Set.of(), Set.of(), Set.of());
        }, "filter rejects null kind element");
        c.expectThrows(NullPointerException.class, () -> {
            filter(null, Set.of(), Set.of(), Set.of(), Set.of(), Set.of());
        }, "filter rejects null channels set");
    }

    private static void packetRules(CheckSupport c) {
        DamagePacket legacyOf = DamagePacket.of(null, null, List.of(slash(10.0F)), null);
        c.equal(AttackForm.UNSPECIFIED, legacyOf.attackForm(), "DamagePacket.of legacy defaults to UNSPECIFIED form");
        c.check(legacyOf.attackTraits().isEmpty(), "DamagePacket.of legacy defaults to empty attack traits");
        DamagePacket legacyCanonical = new DamagePacket(null, null, List.of(slash(10.0F)), null, java.util.Map.of(),
                null, null, null);
        c.equal(AttackForm.UNSPECIFIED, legacyCanonical.attackForm(), "legacy canonical constructor defaults to UNSPECIFIED form");
        c.check(legacyCanonical.attackTraits().isEmpty(), "legacy canonical constructor defaults to empty traits");
        DamagePacket withTraits = DamagePacket.of(null, null, List.of(slash(10.0F)), null, AttackForm.MELEE, Set.of(ARROW));
        c.equal(AttackForm.MELEE, withTraits.attackForm(), "convenience factory keeps attack form");
        c.check(withTraits.attackTraits().contains(ARROW), "convenience factory keeps attack trait");

        Set<ResourceLocation> mutableTraits = new LinkedHashSet<>(Set.of(ARROW));
        DamagePacket copied = DamagePacket.of(null, null, List.of(slash(1.0F)), null, AttackForm.PROJECTILE, mutableTraits);
        mutableTraits.add(BULLET);
        c.check(copied.attackTraits().size() == 1 && copied.attackTraits().contains(ARROW),
                "packet defensively copies attack traits");
        c.expectThrows(UnsupportedOperationException.class, () -> {
            copied.attackTraits().add(PIERCE);
        }, "packet attack traits are immutable");
        c.expectThrows(NullPointerException.class, () -> {
            DamagePacket.of(null, null, List.of(slash(1.0F)), null, null, Set.of());
        }, "packet rejects null attack form");
        c.expectThrows(NullPointerException.class, () -> {
            DamagePacket.of(null, null, List.of(slash(1.0F)), null, AttackForm.PROJECTILE, null);
        }, "packet rejects null attack traits set");
        Set<ResourceLocation> nullTrait = new LinkedHashSet<>();
        nullTrait.add(null);
        c.expectThrows(NullPointerException.class, () -> {
            DamagePacket.of(null, null, List.of(slash(1.0F)), null, AttackForm.PROJECTILE, nullTrait);
        }, "packet rejects null attack trait element");
    }

    private static void immunityResolutionRules(CheckSupport c) {
        ImmunityShieldSpec allKill = new ImmunityShieldSpec(source("all_kill"), ShieldFilter.ALL, -1, ProjectileDisposition.KILL);
        ImmunityShieldState allState = new ImmunityShieldState(allKill, -1);
        c.equal(ShieldType.IMMUNITY, allState.type(), "immunity state exposes type");
        c.equal(source("all_kill"), allState.sourceId(), "immunity state exposes source");
        c.equal(-1, allState.remainingTicks(), "immunity state keeps remaining ticks");

        ImmunityResolution meleeAll = ShieldResolver.resolveImmunity(allState, melee(slash(10.0F)));
        c.check(meleeAll.invalidated(), "ALL immunity invalidates physical melee hit");
        c.check(!meleeAll.projectileDeflected(), "melee immunity does not deflect projectile");
        c.check(meleeAll.projectileDisposition() == null, "melee immunity has no projectile disposition");

        ImmunityResolution fireAll = ShieldResolver.resolveImmunity(allState, melee(fire(10.0F), slash(5.0F)));
        c.check(fireAll.invalidated(), "ALL immunity invalidates whole multi-channel hit");
        c.check(!fireAll.projectileDeflected(), "elemental melee hit is not projectile deflection");

        ImmunityShieldSpec fireOnly = new ImmunityShieldSpec(source("fire_only"),
                filter(Set.of(), Set.of(), Set.of(DamageChannelRegistry.FIRE), Set.of(), Set.of(), Set.of()), -1, ProjectileDisposition.DROP);
        ImmunityShieldState fireState = new ImmunityShieldState(fireOnly, -1);
        c.check(!ShieldResolver.resolveImmunity(fireState, melee(slash(10.0F))).invalidated(),
                "fire-only immunity passes unrelated physical hit");
        c.check(ShieldResolver.resolveImmunity(fireState, melee(fire(10.0F))).invalidated(),
                "fire-only immunity invalidates fire hit");
        c.check(ShieldResolver.resolveImmunity(fireState, melee(slash(10.0F), fire(10.0F))).invalidated(),
                "fire-only immunity invalidates multi-channel hit containing fire");
        ImmunityResolution fireProjectile = ShieldResolver.resolveImmunity(fireState, fireArrowPacket());
        c.check(fireProjectile.invalidated() && fireProjectile.projectileDeflected(),
                "fire-only immunity invalidates and deflects projectile containing fire");
        c.equal(ProjectileDisposition.DROP, fireProjectile.projectileDisposition(),
                "projectile disposition comes from shield spec");

        ShieldFilter arrowOnly = filter(Set.of(), Set.of(), Set.of(), Set.of(), Set.of(AttackForm.PROJECTILE), Set.of(ARROW));
        ImmunityShieldState arrowState = new ImmunityShieldState(
                new ImmunityShieldSpec(source("arrow"), arrowOnly, -1, ProjectileDisposition.KILL), -1);
        ImmunityResolution arrowResult = ShieldResolver.resolveImmunity(arrowState, projectile(Set.of(ARROW), slash(20.0F)));
        c.check(arrowResult.invalidated(), "arrow shield invalidates arrow hit");
        c.check(arrowResult.projectileDeflected(), "arrow shield marks projectile deflection");
        c.equal(ProjectileDisposition.KILL, arrowResult.projectileDisposition(), "arrow shield reports KILL disposition");
        c.check(!ShieldResolver.resolveImmunity(arrowState, projectile(Set.of(BULLET), slash(20.0F))).invalidated(),
                "arrow shield passes bullet projectile");
        c.check(!ShieldResolver.resolveImmunity(arrowState, melee(slash(20.0F))).invalidated(),
                "arrow shield passes melee hit");
        c.check(!ShieldResolver.resolveImmunity(arrowState, DamagePacket.of(null, null, List.of(slash(20.0F)), null,
                AttackForm.PROJECTILE, Set.of(PIERCE))).invalidated(), "arrow shield passes other projectile trait");
        ImmunityShieldSpec dropSpec = new ImmunityShieldSpec(source("drop"), arrowOnly, -1, ProjectileDisposition.DROP);
        ImmunityResolution dropResult = ShieldResolver.resolveImmunity(new ImmunityShieldState(dropSpec, -1),
                projectile(Set.of(ARROW, PIERCE), slash(20.0F)));
        c.check(dropResult.invalidated() && dropResult.projectileDeflected(), "DROP shield deflects arrow projectile");
        c.equal(ProjectileDisposition.DROP, dropResult.projectileDisposition(), "DROP shield reports DROP disposition");

        DamageChannelEntry ignoredFire = fire(10.0F, DamageFlag.IGNORE_SHIELD);
        c.check(!ShieldResolver.resolveImmunity(allState, melee(ignoredFire)).invalidated(),
                "all channels with IGNORE_SHIELD bypass immunity shield");
        c.check(!ShieldResolver.resolveImmunity(allState, projectile(Set.of(ARROW), ignoredFire)).projectileDeflected(),
                "IGNORE_SHIELD projectile is not deflected");
        DamagePacket mixed = projectile(Set.of(ARROW), slash(10.0F, DamageFlag.IGNORE_SHIELD), fire(10.0F));
        ImmunityResolution mixedResult = ShieldResolver.resolveImmunity(allState, mixed);
        c.check(mixedResult.invalidated() && mixedResult.projectileDeflected(),
                "mixed packet with one unflagged channel still triggers whole-hit immunity and deflection");
        c.check(ShieldResolver.passesThroughShield(melee(slash(1.0F, DamageFlag.IGNORE_SHIELD), fire(1.0F, DamageFlag.IGNORE_SHIELD))),
                "passesThroughShield true when all channels carry IGNORE_SHIELD");
        c.check(!ShieldResolver.passesThroughShield(melee(slash(1.0F), fire(1.0F, DamageFlag.IGNORE_SHIELD))),
                "passesThroughShield false when any channel lacks IGNORE_SHIELD");
        c.check(!ShieldResolver.passesThroughShield(melee(slash(1.0F))),
                "passesThroughShield false for ordinary hit");

        ImmunityResolution area = ShieldResolver.resolveImmunity(allState,
                DamagePacket.of(null, null, List.of(slash(10.0F)), null, AttackForm.AREA, Set.of()));
        c.check(area.invalidated() && !area.projectileDeflected() && area.projectileDisposition() == null,
                "AREA hit is invalidated but not treated as projectile deflection");
        c.check(ShieldResolver.resolveImmunity(allState, melee(blunt(1.0F))).invalidated(),
                "ALL immunity invalidates any channel kind");
        c.check(ShieldResolver.resolveImmunity(allState, projectile(Set.of(), water(1.0F))).projectileDeflected(),
                "projectile hit with empty traits is deflected when ALL filter applied");
    }

    private static DamagePacket fireArrowPacket() {
        return projectile(Set.of(ARROW), slash(5.0F), fire(10.0F));
    }

    private static void durabilityResolutionRules(CheckSupport c) {
        DurabilityShieldSpec spec = durabilitySpec("veil", -1, 100.0D, 2);
        DurabilityShieldState full = new DurabilityShieldState(spec, -1, 100.0D);
        c.equal(ShieldType.DURABILITY, full.type(), "durability state exposes type");
        c.equal(source("veil"), full.sourceId(), "durability state exposes source");
        c.equal(-1, full.remainingTicks(), "durability state keeps remaining ticks");
        near(c, 100.0D, full.remainingDurability(), "durability state keeps remaining durability");

        DurabilityHitResult hit = ShieldResolver.applyDurabilityDamage(full, 30.0D);
        near(c, 30.0D, hit.damageApplied(), "30 damage applies 30 to shield");
        near(c, 0.0D, hit.overkill(), "non-lethal hit has no overkill");
        near(c, 70.0D, hit.remainingDurability(), "100 - 30 = 70 remaining durability");
        c.check(!hit.broken(), "70 remaining is not broken");
        near(c, 100.0D, full.remainingDurability(), "resolver does not mutate input state");

        DurabilityHitResult zeroHit = ShieldResolver.applyDurabilityDamage(full, 0.0D);
        near(c, 0.0D, zeroHit.damageApplied(), "zero damage applies nothing");
        near(c, 0.0D, zeroHit.overkill(), "zero damage has no overkill");
        near(c, 100.0D, zeroHit.remainingDurability(), "zero damage keeps durability");
        c.check(!zeroHit.broken(), "zero damage does not break shield");

        DurabilityHitResult fractional = ShieldResolver.applyDurabilityDamage(full, 0.4D);
        near(c, 0.4D, fractional.damageApplied(), "fractional damage applies fractionally at shield layer");
        near(c, 99.6D, fractional.remainingDurability(), "100 - 0.4 = 99.6 remaining durability");
        c.check(!fractional.broken(), "fractional non-lethal damage does not break shield");

        DurabilityHitResult exact = ShieldResolver.applyDurabilityDamage(durabilityState(70.0D, 70.0D), 70.0D);
        near(c, 70.0D, exact.damageApplied(), "exact lethal hit applies full remaining durability");
        near(c, 0.0D, exact.overkill(), "exact lethal hit has no overkill");
        near(c, 0.0D, exact.remainingDurability(), "exact lethal hit leaves zero durability");
        c.check(exact.broken(), "exact lethal hit breaks shield");

        DurabilityHitResult overkill = ShieldResolver.applyDurabilityDamage(durabilityState(70.0D, 70.0D), 100.0D);
        near(c, 70.0D, overkill.damageApplied(), "overkill hit applies only remaining durability");
        near(c, 30.0D, overkill.overkill(), "overkill reports excess 30");
        near(c, 0.0D, overkill.remainingDurability(), "overkill hit leaves zero durability");
        c.check(overkill.broken(), "overkill hit breaks shield");

        DurabilityHitResult onePoint = ShieldResolver.applyDurabilityDamage(durabilityState(1.0D, 1.0D), 1.0D);
        c.check(onePoint.broken(), "single-point shield breaks on 1.0 damage");
        DurabilityHitResult belowOne = ShieldResolver.applyDurabilityDamage(durabilityState(1.0D, 1.0D), 0.5D);
        near(c, 0.5D, belowOne.remainingDurability(), "half-point damage leaves 0.5 durability");
        c.check(!belowOne.broken(), "half-point damage does not break one-point shield");

        DurabilityShieldState veil = durabilityState(180.0D, 180.0D);
        DurabilityHitResult first = ShieldResolver.applyDurabilityDamage(veil, 60.0D);
        near(c, 120.0D, first.remainingDurability(), "first piercing veil hit 60 leaves 120");
        DurabilityShieldSpec veilSpec = durabilitySpec("veil_state", -1, 180.0D, 1);
        DurabilityShieldState afterFirst = new DurabilityShieldState(veilSpec, -1, first.remainingDurability());
        DurabilityHitResult second = ShieldResolver.applyDurabilityDamage(afterFirst, 75.0D);
        near(c, 45.0D, second.remainingDurability(), "second veil hit 75 leaves 45");
        DurabilityShieldState afterSecond = new DurabilityShieldState(veilSpec, -1, second.remainingDurability());
        DurabilityHitResult third = ShieldResolver.applyDurabilityDamage(afterSecond, 45.0D);
        near(c, 0.0D, third.remainingDurability(), "third veil hit 45 breaks shield");
        c.check(third.broken(), "third hit breaks the shield part");

        c.expectThrows(NullPointerException.class, () -> {
            ShieldResolver.applyDurabilityDamage(null, 10.0D);
        }, "durability resolver rejects null state");
        c.expectThrows(IllegalArgumentException.class, () -> {
            ShieldResolver.applyDurabilityDamage(full, -0.1D);
        }, "durability resolver rejects negative damage");
        c.expectThrows(IllegalArgumentException.class, () -> {
            ShieldResolver.applyDurabilityDamage(full, Double.NaN);
        }, "durability resolver rejects NaN damage");
        c.expectThrows(IllegalArgumentException.class, () -> {
            ShieldResolver.applyDurabilityDamage(full, Double.POSITIVE_INFINITY);
        }, "durability resolver rejects infinite damage");
        DurabilityShieldState empty = durabilityState(100.0D, 0.0D);
        c.expectThrows(IllegalArgumentException.class, () -> {
            ShieldResolver.applyDurabilityDamage(empty, 10.0D);
        }, "durability resolver rejects already-empty shield");
    }

    private static void resultValidationRules(CheckSupport c) {
        c.check(!ImmunityResolution.PASS.invalidated() && !ImmunityResolution.PASS.projectileDeflected()
                && ImmunityResolution.PASS.projectileDisposition() == null, "PASS resolution is inert");
        ImmunityResolution invalidatedOnly = new ImmunityResolution(true, false, null);
        c.check(invalidatedOnly.invalidated() && !invalidatedOnly.projectileDeflected(),
                "non-projectile invalidation is valid");
        ImmunityResolution deflected = new ImmunityResolution(true, true, ProjectileDisposition.KILL);
        c.check(deflected.invalidated() && deflected.projectileDeflected(), "projectile invalidation is valid");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ImmunityResolution(false, true, ProjectileDisposition.KILL);
        }, "passing resolution cannot deflect projectile");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ImmunityResolution(false, false, ProjectileDisposition.DROP);
        }, "passing resolution cannot carry disposition");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ImmunityResolution(true, false, ProjectileDisposition.KILL);
        }, "non-deflected resolution cannot carry disposition");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new ImmunityResolution(true, true, null);
        }, "deflected resolution requires disposition");

        DurabilityHitResult valid = new DurabilityHitResult(10.0D, 5.0D, 0.0D, true);
        near(c, 10.0D, valid.damageApplied(), "valid broken durability result keeps damage applied");
        c.check(valid.broken(), "valid broken durability result reports broken");
        DurabilityHitResult alive = new DurabilityHitResult(10.0D, 0.0D, 5.0D, false);
        c.check(!alive.broken(), "valid surviving durability result reports not broken");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DurabilityHitResult(10.0D, 0.0D, 0.0D, false);
        }, "zero remaining durability without broken flag rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DurabilityHitResult(10.0D, 0.0D, 1.0D, true);
        }, "broken flag with positive remaining durability rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DurabilityHitResult(-1.0D, 0.0D, 5.0D, false);
        }, "negative damageApplied rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DurabilityHitResult(1.0D, -1.0D, 5.0D, false);
        }, "negative overkill rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DurabilityHitResult(1.0D, 0.0D, -1.0D, false);
        }, "negative remaining durability rejected");
        c.expectThrows(IllegalArgumentException.class, () -> {
            new DurabilityHitResult(Double.NaN, 0.0D, 5.0D, false);
        }, "non-finite damageApplied rejected");
    }
}