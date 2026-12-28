package top.matcha.somatics.api.damage;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.common.damage.VanillaDamageAdapter;

/**
 * 原版伤害适配纯规则自检：来源分类、通道/肉质映射、攻击形态、特性登记与 hurt 返回值映射.
 */
public final class VanillaDamageAdapterChecks {

    private VanillaDamageAdapterChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        mappingRules(c);
        classificationRules(c);
        traitAndResultRules(c);
        return c.count();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("somatics_core", path);
    }

    private static void mappingRules(CheckSupport c) {
        VanillaDamageAdapter.DamageMapping fallback = VanillaDamageAdapter.selectMapping(Set.of(), null);
        c.equal(DamageChannelRegistry.GENERIC_PHYSICAL, fallback.channelId(), "empty tags map to generic physical");
        c.equal(DamageChannelRegistry.GENERIC_PHYSICAL, fallback.damageTypeTag(), "empty tags use generic physical hitzone key");

        Set<ResourceLocation> tags = new LinkedHashSet<>();
        tags.add(DamageChannelRegistry.FIRE);
        VanillaDamageAdapter.DamageMapping fire = VanillaDamageAdapter.selectMapping(tags, null);
        c.equal(DamageChannelRegistry.FIRE, fire.channelId(), "registered channel tag maps directly to that channel");
        c.equal(DamageChannelRegistry.FIRE, fire.damageTypeTag(), "registered channel tag is preserved as hitzone key");

        Map<ResourceLocation, Integer> profile = new LinkedHashMap<>();
        ResourceLocation custom = id("custom_slash");
        ResourceLocation other = id("other_tag");
        profile.put(other, 50);
        profile.put(custom, 35);
        Set<ResourceLocation> customTags = new LinkedHashSet<>();
        customTags.add(custom);
        VanillaDamageAdapter.DamageMapping customMapping = VanillaDamageAdapter.selectMapping(customTags, profile);
        c.equal(DamageChannelRegistry.GENERIC_PHYSICAL, customMapping.channelId(), "custom hitzone tag falls back to generic physical channel");
        c.equal(custom, customMapping.damageTypeTag(), "custom hitzone tag is preserved as hitzone key");

        Set<ResourceLocation> both = new LinkedHashSet<>();
        both.add(custom);
        both.add(other);
        VanillaDamageAdapter.DamageMapping ordered = VanillaDamageAdapter.selectMapping(both, profile);
        c.equal(other, ordered.damageTypeTag(), "hitzone profile insertion order decides first matching tag");

        Map<ResourceLocation, Integer> projectileProfile = new LinkedHashMap<>();
        projectileProfile.put(DamageChannelRegistry.PROJECTILE, 80);
        Set<ResourceLocation> projectileTags = Set.of(DamageChannelRegistry.PROJECTILE);
        VanillaDamageAdapter.DamageMapping projectile = VanillaDamageAdapter.selectMapping(projectileTags, projectileProfile);
        c.equal(DamageChannelRegistry.PROJECTILE, projectile.channelId(), "registered physical hitzone key keeps its channel");
        c.equal(DamageChannelRegistry.PROJECTILE, projectile.damageTypeTag(), "registered physical hitzone key kept");

        Map<ResourceLocation, Integer> fireProfile = new LinkedHashMap<>();
        fireProfile.put(DamageChannelRegistry.FIRE, 0);
        VanillaDamageAdapter.DamageMapping fireMapped = VanillaDamageAdapter.selectMapping(Set.of(DamageChannelRegistry.FIRE), fireProfile);
        c.equal(DamageChannelRegistry.FIRE, fireMapped.channelId(), "registered elemental hitzone key maps to elemental channel");
        c.equal(DamageChannelRegistry.FIRE, fireMapped.damageTypeTag(), "elemental hitzone key kept");

        VanillaDamageAdapter.DamageMapping vanillaOnly = VanillaDamageAdapter.selectMapping(Set.of(DamageTypeTags.IS_PROJECTILE.location()), null);
        c.equal(DamageChannelRegistry.GENERIC_PHYSICAL, vanillaOnly.channelId(), "vanilla-only tag maps to generic physical");
        c.equal(DamageChannelRegistry.GENERIC_PHYSICAL, vanillaOnly.damageTypeTag(), "vanilla-only tag uses generic hitzone key");
    }

    private static void classificationRules(CheckSupport c) {
        c.check(VanillaDamageAdapter.isAttackLike(Set.of(), true), "source with entity is attack-like");
        c.check(!VanillaDamageAdapter.isAttackLike(Set.of(), false), "source without entity/tags is not attack-like");
        c.check(VanillaDamageAdapter.isAttackLike(Set.of(DamageTypeTags.IS_PROJECTILE.location()), false),
                "projectile tag is attack-like");
        c.check(VanillaDamageAdapter.isAttackLike(Set.of(DamageTypeTags.IS_EXPLOSION.location()), false),
                "explosion tag is attack-like");
        c.check(!VanillaDamageAdapter.isAttackLike(Set.of(DamageTypeTags.IS_FIRE.location()), false),
                "environmental fire tag without entity is not attack-like");
        c.check(!VanillaDamageAdapter.isAttackLike(Set.of(DamageTypeTags.IS_FALL.location()), false),
                "fall damage is not attack-like");
        c.check(!VanillaDamageAdapter.isAttackLike(Set.of(DamageTypeTags.IS_DROWNING.location()), false),
                "drowning is not attack-like");
        c.check(!VanillaDamageAdapter.isAttackLike(Set.of(DamageTypeTags.IS_FREEZING.location()), false),
                "freezing is not attack-like");

        c.equal(AttackForm.AREA, VanillaDamageAdapter.classifyAttackForm(
                Set.of(DamageTypeTags.IS_EXPLOSION.location()), true, true), "explosion tag classified AREA first");
        c.equal(AttackForm.PROJECTILE, VanillaDamageAdapter.classifyAttackForm(Set.of(), true, true),
                "direct projectile classified PROJECTILE");
        c.equal(AttackForm.PROJECTILE, VanillaDamageAdapter.classifyAttackForm(
                Set.of(DamageTypeTags.IS_PROJECTILE.location()), false, true), "projectile tag classified PROJECTILE");
        c.equal(AttackForm.MELEE, VanillaDamageAdapter.classifyAttackForm(Set.of(), false, true),
                "living attacker classified MELEE");
        c.equal(AttackForm.OTHER, VanillaDamageAdapter.classifyAttackForm(Set.of(), false, false),
                "unclassified source classified OTHER");
    }

    private static void traitAndResultRules(CheckSupport c) {
        VanillaDamageAdapter.clearProjectileAttackTraits();
        c.check(VanillaDamageAdapter.projectileAttackTraits().isEmpty(), "projectile traits start empty");
        ResourceLocation shared = ResourceLocation.fromNamespaceAndPath("motion_value", "check_arrow_bullet");
        VanillaDamageAdapter.addProjectileAttackTrait(shared);
        c.check(VanillaDamageAdapter.projectileAttackTraits().contains(shared), "registered projectile trait is visible");
        c.expectThrows(UnsupportedOperationException.class,
                () -> VanillaDamageAdapter.projectileAttackTraits().add(id("x")), "projectile traits snapshot is unmodifiable");
        VanillaDamageAdapter.clearProjectileAttackTraits();
        c.check(VanillaDamageAdapter.projectileAttackTraits().isEmpty(), "projectile traits cleared");

        c.check(VanillaDamageAdapter.isHurtHandled(ResolutionContext.zeroReceipt(
                ResolutionOutcome.SETTLED, false, false, null, DamageResultFlags.ZERO_DAMAGE)), "SETTLED handled true");
        c.check(VanillaDamageAdapter.isHurtHandled(ResolutionContext.zeroReceipt(
                ResolutionOutcome.INVALIDATED, true, false, null, DamageResultFlags.SHIELDED)), "INVALIDATED handled true");
        c.check(!VanillaDamageAdapter.isHurtHandled(ResolutionContext.zeroReceipt(
                ResolutionOutcome.PREVIEW, false, false, null, DamageResultFlags.ZERO_DAMAGE)), "PREVIEW handled false");
        c.check(!VanillaDamageAdapter.isHurtHandled(ResolutionContext.zeroReceipt(
                ResolutionOutcome.CANCELLED, true, false, null, DamageResultFlags.CANCELLED)), "CANCELLED handled false");
        c.check(!VanillaDamageAdapter.isHurtHandled(ResolutionContext.zeroReceipt(
                ResolutionOutcome.DUPLICATE, true, false, null, DamageResultFlags.DUPLICATE)), "DUPLICATE handled false");
        c.check(!VanillaDamageAdapter.isHurtHandled(ResolutionContext.zeroReceipt(
                ResolutionOutcome.TARGET_UNAVAILABLE, true, false, null, DamageResultFlags.TARGET_UNAVAILABLE)),
                "TARGET_UNAVAILABLE handled false");
    }
}