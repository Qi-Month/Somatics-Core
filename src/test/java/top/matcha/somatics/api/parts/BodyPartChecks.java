package top.matcha.somatics.api.parts;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import top.matcha.somatics.api.CheckSupport;

/**
 * 怪物部位注册层的自检用例.
 */
public final class BodyPartChecks {

    private static final AtomicInteger SEQUENCE = new AtomicInteger();
    private static final AtomicInteger TYPE_SEQUENCE = new AtomicInteger();
    private static final AtomicInteger DEFINITION_SEQUENCE = new AtomicInteger();

    private BodyPartChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        breakStageRules(c);
        definitionRules(c);
        definitionCollectionRules(c);
        registryRules(c);
        return c.count();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("somatics_core", path);
    }

    private static ResourceLocation nextTag(String hint) {
        return ResourceLocation.fromNamespaceAndPath("somatics_core", "check_tag/" + hint + "_" + SEQUENCE.incrementAndGet());
    }

    private static ResourceLocation nextPartId() {
        return ResourceLocation.fromNamespaceAndPath("somatics_core", "check_part/" + DEFINITION_SEQUENCE.incrementAndGet());
    }

    // 自检使用已注册的原版 EntityType 作为键；Forge 在原版引导后冻结注册表, 不能再临时创建新的 EntityType.
    private static final EntityType<?>[] AVAILABLE_TYPES = {
            EntityType.PIG, EntityType.COW, EntityType.SHEEP, EntityType.CHICKEN,
            EntityType.ZOMBIE, EntityType.SKELETON, EntityType.CREEPER, EntityType.SPIDER
    };

    @SuppressWarnings("unchecked")
    private static EntityType<LivingEntity> nextEntityType() {
        int index = TYPE_SEQUENCE.getAndIncrement();
        if (index >= AVAILABLE_TYPES.length) {
            throw new IllegalStateException("Not enough distinct EntityType constants for the self-check");
        }
        return (EntityType<LivingEntity>) (EntityType<?>) AVAILABLE_TYPES[index];
    }

    private static BodyPartDefinition definition(ResourceLocation id, int boxCount, List<BreakStage> stages,
                                                  Map<ResourceLocation, Integer> hitzones, Set<ResourceLocation> tags) {
        PartPositioner positioner = (host, partialTick) -> new AABB[boxCount];
        return new BodyPartDefinition(id, hitzones, stages, boxCount, positioner, tags);
    }

    private static BodyPartDefinition simpleDefinition(ResourceLocation id) {
        return definition(id, 1, List.of(new BreakStage(100.0F, BreakBehavior.BREAK)), Map.of(), Set.of());
    }

    private static void breakStageRules(CheckSupport c) {
        BreakStage breakStage = new BreakStage(10.0F, BreakBehavior.BREAK);
        c.equal(10.0F, breakStage.durability(), "BREAK stage durability");
        c.equal(BreakBehavior.BREAK, breakStage.behavior(), "BREAK stage behavior");
        c.check(breakStage.severedEntity() == null, "BREAK stage without severed entity must keep it null");

        EntityType<LivingEntity> dummy = nextEntityType();
        c.expectThrows(IllegalArgumentException.class, () -> new BreakStage(10.0F, BreakBehavior.BREAK, dummy),
                "BREAK stage with a non-null severed entity must be rejected");

        BreakStage severWithoutEntity = new BreakStage(0.5F, BreakBehavior.SEVER);
        c.check(severWithoutEntity.severedEntity() == null, "SEVER stage may omit the severed entity");
        c.equal(BreakBehavior.SEVER, severWithoutEntity.behavior(), "SEVER stage behavior");

        BreakStage severWithEntity = new BreakStage(Float.MAX_VALUE, BreakBehavior.SEVER, dummy);
        c.check(severWithEntity.severedEntity() == dummy, "SEVER stage must keep its severed entity type");
        c.equal(Float.MAX_VALUE, severWithEntity.durability(), "large finite durability must be accepted");

        c.expectThrows(IllegalArgumentException.class, () -> new BreakStage(0.0F, BreakBehavior.BREAK),
                "zero durability must be rejected");
        c.expectThrows(IllegalArgumentException.class, () -> new BreakStage(-1.0F, BreakBehavior.SEVER),
                "negative durability must be rejected");
        c.expectThrows(IllegalArgumentException.class, () -> new BreakStage(Float.NaN, BreakBehavior.BREAK),
                "NaN durability must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new BreakStage(Float.POSITIVE_INFINITY, BreakBehavior.BREAK),
                "positive infinity durability must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> new BreakStage(Float.NEGATIVE_INFINITY, BreakBehavior.SEVER),
                "negative infinity durability must be rejected");
        c.expectThrows(NullPointerException.class, () -> new BreakStage(1.0F, null),
                "null break behavior must be rejected");
    }

    private static void definitionRules(CheckSupport c) {
        ResourceLocation partId = id("tail");
        ResourceLocation slash = nextTag("slash");
        ResourceLocation blunt = nextTag("blunt");
        ResourceLocation fire = nextTag("fire");
        EntityType<LivingEntity> dummy = nextEntityType();
        Map<ResourceLocation, Integer> zones = new LinkedHashMap<>();
        zones.put(slash, 75);
        zones.put(blunt, 100);
        zones.put(fire, 30);
        List<BreakStage> stages = List.of(
                new BreakStage(100.0F, BreakBehavior.BREAK),
                new BreakStage(200.0F, BreakBehavior.SEVER, dummy));
        Set<ResourceLocation> tags = new LinkedHashSet<>(List.of(id("tag/tail"), id("tag/cuttable")));

        BodyPartDefinition def = definition(partId, 3, stages, zones, tags);
        c.equal(partId, def.id(), "definition id");
        c.equal(3, def.boxCount(), "definition boxCount");
        c.equal(stages, def.stages(), "definition stages");
        c.equal(2, def.stages().size(), "definition keeps stage order");
        c.equal(BreakBehavior.SEVER, def.stages().get(1).behavior(), "second stage behavior");
        c.equal(tags, def.tags(), "definition tags");
        c.check(!def.unbreakable(), "definition with stages must not be unbreakable");

        c.equal(75, def.hitzoneFor(slash), "configured slash hitzone");
        c.equal(100, def.hitzoneFor(blunt), "configured 100 hitzone");
        c.equal(30, def.hitzoneFor(fire), "configured fire hitzone");
        c.equal(BodyPartDefinition.DEFAULT_HITZONE, def.hitzoneFor(nextTag("unconfigured")),
                "unconfigured damage type must use default 100");
        c.equal(100, def.hitzoneFor(null), "null damage type must use default 100");
        c.equal(1, BodyPartDefinition.MIN_HITZONE, "minimum hitzone constant");
        c.equal(100, BodyPartDefinition.MAX_HITZONE, "maximum hitzone constant");

        ResourceLocation oneTag = nextTag("one");
        ResourceLocation hundredTag = nextTag("hundred");
        BodyPartDefinition boundary = definition(nextPartId(), 1, List.of(),
                Map.of(oneTag, 1, hundredTag, 100), Set.of());
        c.equal(1, boundary.hitzoneFor(oneTag), "hitzone 1 accepted");
        c.equal(100, boundary.hitzoneFor(hundredTag), "hitzone 100 accepted");
        c.check(boundary.unbreakable(), "empty stage list must mean unbreakable");
        c.check(boundary.stages().isEmpty(), "empty stage list must stay empty");
        c.equal(BodyPartDefinition.DEFAULT_HITZONE, boundary.hitzoneFor(null),
                "empty hitzone table defaults to 100");
        BodyPartDefinition empty = definition(nextPartId(), 1, List.of(), Map.of(), Set.of());
        c.equal(BodyPartDefinition.DEFAULT_HITZONE, empty.hitzoneFor(nextTag("missing")),
                "empty map defaults to 100");

        c.expectThrows(NullPointerException.class,
                () -> definition(null, 1, List.of(), Map.of(), Set.of()), "null id must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> definition(nextPartId(), 1, List.of(), null, Set.of()), "null hitzones must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> definition(nextPartId(), 1, null, Map.of(), Set.of()), "null stages must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> new BodyPartDefinition(nextPartId(), Map.of(), List.of(), 1, null, Set.of()),
                "null positioner must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> definition(nextPartId(), 1, List.of(), Map.of(), null), "null tags must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> definition(nextPartId(), 0, List.of(), Map.of(), Set.of()), "boxCount 0 must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> definition(nextPartId(), -2, List.of(), Map.of(), Set.of()), "negative boxCount must be rejected");
        List<BreakStage> withNullStage = new ArrayList<>();
        withNullStage.add(null);
        c.expectThrows(NullPointerException.class,
                () -> definition(nextPartId(), 1, withNullStage, Map.of(), Set.of()), "null stage element must be rejected");
        Set<ResourceLocation> withNullTag = new LinkedHashSet<>();
        withNullTag.add(null);
        c.expectThrows(NullPointerException.class,
                () -> definition(nextPartId(), 1, List.of(), Map.of(), withNullTag), "null tag element must be rejected");

        ResourceLocation zeroTag = nextTag("zero");
        c.expectThrows(IllegalArgumentException.class,
                () -> definition(nextPartId(), 1, List.of(), Map.of(zeroTag, 0), Set.of()),
                "hitzone 0 must be rejected");
        ResourceLocation highTag = nextTag("high");
        c.expectThrows(IllegalArgumentException.class,
                () -> definition(nextPartId(), 1, List.of(), Map.of(highTag, 101), Set.of()),
                "hitzone 101 must be rejected");
        ResourceLocation negativeTag = nextTag("negative");
        c.expectThrows(IllegalArgumentException.class,
                () -> definition(nextPartId(), 1, List.of(), Map.of(negativeTag, -1), Set.of()),
                "negative hitzone must be rejected");
        Map<ResourceLocation, Integer> nullValueMap = new HashMap<>();
        nullValueMap.put(nextTag("null_value"), null);
        c.expectThrows(NullPointerException.class,
                () -> definition(nextPartId(), 1, List.of(), nullValueMap, Set.of()),
                "null hitzone value must be rejected");
        Map<ResourceLocation, Integer> nullKeyMap = new HashMap<>();
        nullKeyMap.put(null, 50);
        c.expectThrows(NullPointerException.class,
                () -> definition(nextPartId(), 1, List.of(), nullKeyMap, Set.of()),
                "null hitzone key must be rejected");

        AABB[] boxes = def.positioner().resolve(null, 0.5F);
        c.check(boxes != null && boxes.length == def.boxCount(),
                "positioner must be callable through the definition and match boxCount");
    }

    private static void definitionCollectionRules(CheckSupport c) {
        ResourceLocation slash = nextTag("slash");
        ResourceLocation extraTag = nextTag("extra");
        Map<ResourceLocation, Integer> sourceZones = new LinkedHashMap<>();
        sourceZones.put(slash, 75);
        List<BreakStage> sourceStages = new ArrayList<>();
        sourceStages.add(new BreakStage(100.0F, BreakBehavior.BREAK));
        Set<ResourceLocation> sourceTags = new LinkedHashSet<>();
        sourceTags.add(id("tag/head"));

        BodyPartDefinition def = definition(nextPartId(), 2, sourceStages, sourceZones, sourceTags);
        sourceZones.put(slash, 10);
        sourceStages.add(new BreakStage(50.0F, BreakBehavior.SEVER));
        sourceTags.add(extraTag);

        c.equal(75, def.hitzones().get(slash), "hitzone table must be defensively copied");
        c.equal(1, def.stages().size(), "stage list must be defensively copied");
        c.check(!def.tags().contains(extraTag), "tag set must be defensively copied");

        c.expectThrows(UnsupportedOperationException.class,
                () -> def.hitzones().put(nextTag("illegal"), 50), "hitzone table must be unmodifiable");
        c.expectThrows(UnsupportedOperationException.class,
                () -> def.stages().add(new BreakStage(1.0F, BreakBehavior.BREAK)), "stage list must be unmodifiable");
        c.expectThrows(UnsupportedOperationException.class,
                () -> def.tags().add(nextTag("illegal")), "tag set must be unmodifiable");
    }

    private static void registryRules(CheckSupport c) {
        EntityType<LivingEntity> typeA = nextEntityType();
        EntityType<LivingEntity> typeB = nextEntityType();
        EntityType<LivingEntity> typeC = nextEntityType();
        ResourceLocation head = nextPartId();
        ResourceLocation tail = nextPartId();

        c.check(typeA != typeB, "distinct entity types must be distinct tokens");
        c.check(BodyPartRegistry.getAll(typeA).isEmpty(), "unregistered type must return empty map");
        c.check(BodyPartRegistry.get(typeA, head).isEmpty(), "unregistered type must have no part definitions");

        BodyPartRegistry.register(typeA, simpleDefinition(head), simpleDefinition(tail));
        c.equal(2, BodyPartRegistry.getAll(typeA).size(), "both parts must be registered");
        c.equal(head, BodyPartRegistry.get(typeA, head).orElseThrow().id(), "head part must be readable");
        c.equal(tail, BodyPartRegistry.get(typeA, tail).orElseThrow().id(), "tail part must be readable");
        List<ResourceLocation> order = new ArrayList<>(BodyPartRegistry.getAll(typeA).keySet());
        c.equal(List.of(head, tail), order, "getAll must keep registration order");
        c.expectThrows(UnsupportedOperationException.class,
                () -> BodyPartRegistry.getAll(typeA).put(nextPartId(), simpleDefinition(nextPartId())),
                "getAll map must be unmodifiable");
        c.expectThrows(UnsupportedOperationException.class, () -> BodyPartRegistry.getAll(typeA).clear(),
                "getAll map must not be clearable");

        c.check(BodyPartRegistry.getAll(typeB).isEmpty(), "another type must not inherit registrations");
        BodyPartRegistry.register(typeB, simpleDefinition(head));
        c.equal(head, BodyPartRegistry.get(typeB, head).orElseThrow().id(),
                "same part id must be allowed on a different entity type");
        c.check(BodyPartRegistry.get(typeB, tail).isEmpty(), "type B must not see type A only parts");

        c.expectThrows(IllegalStateException.class,
                () -> BodyPartRegistry.register(typeA, simpleDefinition(head)), "duplicate id across calls must fail");
        c.equal(2, BodyPartRegistry.getAll(typeA).size(), "rejected duplicate must not change registrations");

        ResourceLocation fresh = nextPartId();
        c.expectThrows(IllegalStateException.class,
                () -> BodyPartRegistry.register(typeA, simpleDefinition(fresh), simpleDefinition(tail)),
                "duplicate later in the same call must fail");
        c.check(BodyPartRegistry.get(typeA, fresh).isEmpty(),
                "a failed multi-part registration must not partially register earlier parts");
        c.equal(2, BodyPartRegistry.getAll(typeA).size(), "failed call must not change registry size");

        c.expectThrows(IllegalStateException.class,
                () -> BodyPartRegistry.register(typeC, simpleDefinition(head), simpleDefinition(head)),
                "duplicate ids within a single call must be rejected");
        c.check(BodyPartRegistry.getAll(typeC).isEmpty(),
                "a rejected first registration must leave the entity type unregistered");

        c.expectThrows(NullPointerException.class,
                () -> BodyPartRegistry.register(null, simpleDefinition(nextPartId())), "null entity type must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> BodyPartRegistry.register(typeA, (BodyPartDefinition[]) null), "null parts array must be rejected");
        c.expectThrows(IllegalArgumentException.class,
                () -> BodyPartRegistry.register(typeA, simpleDefinition(nextPartId()), null),
                "null part element must be rejected");
        c.expectThrows(NullPointerException.class, () -> BodyPartRegistry.get(null, head),
                "get with null entity type must be rejected");
        c.expectThrows(NullPointerException.class, () -> BodyPartRegistry.get(typeA, null),
                "get with null part id must be rejected");
        c.expectThrows(NullPointerException.class, () -> BodyPartRegistry.getAll(null),
                "getAll with null entity type must be rejected");
        int beforeEmptyCall = BodyPartRegistry.getAll(typeC).size();
        BodyPartRegistry.register(typeC);
        c.equal(beforeEmptyCall, BodyPartRegistry.getAll(typeC).size(), "empty registration must be a no-op");
    }
}
