package top.matcha.somatics.api.parts;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import top.matcha.somatics.api.CheckSupport;

/**
 * 阶段肉质覆盖, HitzoneProfile 与 HitzoneApi 纯计算自检.
 */
public final class HitzoneChecks {

    private HitzoneChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        stageOverrideRules(c);
        profileRules(c);
        effectiveRules(c);
        return c.count();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("somatics_core", path);
    }

    private static BodyPartDefinition definition(ResourceLocation id, Map<ResourceLocation, Integer> base,
                                                 List<BreakStage> stages) {
        return new BodyPartDefinition(id, base, stages, 1, (host, partialTick) -> new AABB[1], Set.of());
    }

    private static void stageOverrideRules(CheckSupport c) {
        BreakStage plain = new BreakStage(10.0F, BreakBehavior.BREAK);
        c.check(plain.hitzoneOverrides().isEmpty(), "legacy stage constructor must default to empty overrides");
        c.check(new BreakStage(10.0F, BreakBehavior.SEVER, null).hitzoneOverrides().isEmpty(),
                "three-argument constructor must default to empty overrides");
        ResourceLocation slash = id("hitzone_check/slash");
        Map<ResourceLocation, Integer> source = new LinkedHashMap<>();
        source.put(slash, 80);
        BreakStage withOverride = new BreakStage(50.0F, BreakBehavior.BREAK, null, source);
        source.put(slash, 10);
        c.equal(80, withOverride.hitzoneOverrides().get(slash), "overrides must be defensively copied");
        c.expectThrows(UnsupportedOperationException.class,
                () -> withOverride.hitzoneOverrides().put(slash, 20), "overrides must be unmodifiable");
        c.equal(0, new BreakStage(5.0F, BreakBehavior.BREAK, null,
                Map.of(id("hitzone_check/immune"), 0)).hitzoneOverrides().get(id("hitzone_check/immune")),
                "hitzone override 0 must be accepted");
        c.equal(100, new BreakStage(5.0F, BreakBehavior.BREAK, null,
                Map.of(id("hitzone_check/full"), 100)).hitzoneOverrides().get(id("hitzone_check/full")),
                "hitzone override 100 must be accepted");
        c.expectThrows(IllegalArgumentException.class,
                () -> new BreakStage(5.0F, BreakBehavior.BREAK, null, Map.of(slash, -1)),
                "negative hitzone override must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new BreakStage(5.0F, BreakBehavior.BREAK, null, Map.of(slash, 101)),
                "hitzone override above 100 must be rejected");
        Map<ResourceLocation, Integer> nullValue = new HashMap<>();
        nullValue.put(slash, null);
        c.expectThrows(NullPointerException.class,
                () -> new BreakStage(5.0F, BreakBehavior.BREAK, null, nullValue),
                "null hitzone override value must be rejected");
        Map<ResourceLocation, Integer> nullKey = new HashMap<>();
        nullKey.put(null, 50);
        c.expectThrows(NullPointerException.class,
                () -> new BreakStage(5.0F, BreakBehavior.BREAK, null, nullKey),
                "null hitzone override key must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> new BreakStage(5.0F, BreakBehavior.BREAK, null, null),
                "null hitzone override map must be rejected");
    }

    private static void profileRules(CheckSupport c) {
        ResourceLocation slash = id("profile/slash");
        ResourceLocation fire = id("profile/fire");
        Map<ResourceLocation, Integer> source = new LinkedHashMap<>();
        source.put(slash, 60);
        source.put(fire, 0);
        HitzoneProfile profile = new HitzoneProfile(source);
        source.put(slash, 10);
        c.equal(60, profile.get(slash), "profile must defensively copy channels");
        c.equal(0, profile.get(fire), "profile must keep zero hitzone");
        c.equal(HitzoneProfile.DEFAULT_HITZONE, profile.get(id("profile/missing")),
                "unconfigured channel must default to 100");
        c.equal(HitzoneProfile.DEFAULT_HITZONE, profile.get(null), "null channel lookup must default to 100");
        c.check(!profile.isEmpty(), "non-empty profile must report not empty");
        c.check(new HitzoneProfile(Map.of()).isEmpty(), "empty profile must report empty");
        c.expectThrows(UnsupportedOperationException.class,
                () -> profile.channels().put(slash, 10), "profile channels must be unmodifiable");
        c.expectThrows(NullPointerException.class,
                () -> new HitzoneProfile(null), "null profile map must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new HitzoneProfile(Map.of(slash, 101)), "profile 101 must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new HitzoneProfile(Map.of(slash, -1)), "profile -1 must be rejected");
        Map<ResourceLocation, Integer> nullValue = new HashMap<>();
        nullValue.put(slash, null);
        c.expectThrows(NullPointerException.class,
                () -> new HitzoneProfile(nullValue), "profile null value must be rejected");
        Map<ResourceLocation, Integer> nullKey = new HashMap<>();
        nullKey.put(null, 50);
        c.expectThrows(NullPointerException.class,
                () -> new HitzoneProfile(nullKey), "profile null key must be rejected");
    }

    private static void effectiveRules(CheckSupport c) {
        ResourceLocation slash = id("effective/slash");
        ResourceLocation blunt = id("effective/blunt");
        ResourceLocation fire = id("effective/fire");
        ResourceLocation water = id("effective/water");
        Map<ResourceLocation, Integer> base = new LinkedHashMap<>();
        base.put(slash, 50);
        base.put(fire, 20);
        BreakStage stageZero = new BreakStage(100.0F, BreakBehavior.BREAK, null,
                Map.of(slash, 80, fire, 30));
        BreakStage stageOne = new BreakStage(100.0F, BreakBehavior.BREAK, null,
                Map.of(slash, 60, water, 10));
        BreakStage stageTwoSevers = new BreakStage(50.0F, BreakBehavior.SEVER, null,
                Map.of(slash, 90));
        BodyPartDefinition definition = definition(id("effective/tail"), base, List.of(stageZero, stageOne, stageTwoSevers));

        HitzoneProfile baseProfile = HitzoneApi.getBaseProfile(definition);
        c.equal(50, baseProfile.get(slash), "base profile slash");
        c.equal(20, baseProfile.get(fire), "base profile fire");
        c.equal(100, baseProfile.get(blunt), "base profile unconfigured blunt");
        c.equal(100, baseProfile.get(water), "base profile unconfigured water");
        c.expectThrows(UnsupportedOperationException.class,
                () -> baseProfile.channels().put(slash, 1), "base profile must be unmodifiable");

        HitzoneProfile initial = HitzoneApi.getEffectiveProfile(definition, 0, false, false);
        c.equal(80, initial.get(slash), "stage 0 override slash");
        c.equal(30, initial.get(fire), "stage 0 override fire");
        c.equal(100, initial.get(blunt), "stage 0 unconfigured blunt falls back to default");
        c.equal(100, initial.get(water), "stage 0 unconfigured water falls back to default");
        HitzoneProfile second = HitzoneApi.getEffectiveProfile(definition, 1, false, false);
        c.equal(60, second.get(slash), "stage 1 override slash");
        c.equal(10, second.get(water), "stage 1 new override key");
        c.equal(20, second.get(fire), "stage 1 omitted key falls back to base fire");
        c.equal(100, second.get(blunt), "stage 1 unconfigured blunt falls back to default");
        HitzoneProfile highStage = HitzoneApi.getEffectiveProfile(definition, 99, false, false);
        c.equal(90, highStage.get(slash), "unbroken out-of-range stage must clamp to the last stage");
        HitzoneProfile negativeStage = HitzoneApi.getEffectiveProfile(definition, -5, false, false);
        c.equal(80, negativeStage.get(slash), "negative stage must clamp to the first stage");

        HitzoneProfile brokenSever = HitzoneApi.getEffectiveProfile(definition, 3, true, true);
        c.equal(50, brokenSever.get(slash), "severed part must ignore stage overrides");
        c.equal(20, brokenSever.get(fire), "severed part keeps base fire");
        c.equal(100, brokenSever.get(water), "severed part has no stage water override");
        HitzoneProfile severedActive = HitzoneApi.getEffectiveProfile(definition, 0, false, true);
        c.equal(50, severedActive.get(slash), "severed flag ignores active stage overrides");

        BreakStage lastBreak = new BreakStage(40.0F, BreakBehavior.BREAK, null, Map.of(slash, 70, water, 25));
        BodyPartDefinition breakLast = definition(id("effective/break_last"), base,
                List.of(stageZero, lastBreak));
        HitzoneProfile fullyBroken = HitzoneApi.getEffectiveProfile(breakLast, 2, true, false);
        c.equal(70, fullyBroken.get(slash), "fully broken BREAK part keeps last stage override slash");
        c.equal(25, fullyBroken.get(water), "fully broken BREAK part keeps last stage override water");
        c.equal(20, fullyBroken.get(fire), "fully broken BREAK part keeps base fire");

        BodyPartDefinition unbreakable = definition(id("effective/unbreakable"), base, List.of());
        HitzoneProfile unbreakableProfile = HitzoneApi.getEffectiveProfile(unbreakable, 0, false, false);
        c.equal(50, unbreakableProfile.get(slash), "unbreakable part uses base slash");
        c.equal(20, unbreakableProfile.get(fire), "unbreakable part uses base fire");

        BodyPartDefinition noOverrides = definition(id("effective/no_overrides"), base,
                List.of(new BreakStage(10.0F, BreakBehavior.BREAK), stageTwoSevers));
        HitzoneProfile plainStage = HitzoneApi.getEffectiveProfile(noOverrides, 0, false, false);
        c.equal(50, plainStage.get(slash), "stage without overrides keeps base slash");

        c.expectThrows(NullPointerException.class,
                () -> HitzoneApi.getBaseProfile(null), "null definition for base profile must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> HitzoneApi.getEffectiveProfile(null, 0, false, false),
                "null definition for effective profile must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> HitzoneApi.getProfile(null, id("effective/tail")), "null entity must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> HitzoneApi.getProfile(null, null), "null entity and part must be rejected");
    }
}
