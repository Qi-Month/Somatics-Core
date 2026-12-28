package top.matcha.somatics.api.state;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.common.network.EntityStateSyncPacket;
import top.matcha.somatics.common.state.EntityStateClientCache;
import top.matcha.somatics.common.state.EntityStateNbt;

/**
 * 实体状态 API 层自检：注册定义与校验、NBT 持久化编解码、同步包往返与客户端本地倒计时.
 */
public final class EntityStateChecks {

    private EntityStateChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        definitionAndRegistry(c);
        persistenceCodec(c);
        syncPacketCodec(c);
        clientCountdown(c);
        return c.count();
    }

    private static ResourceLocation state(String name) {
        return ResourceLocation.fromNamespaceAndPath("somatics_check", "api_state_" + name);
    }

    private static void definitionAndRegistry(CheckSupport c) {
        c.equal(-1, new EntityStateDefinition(-1).defaultDurationTicks(), "definition accepts permanent -1");
        c.check(new EntityStateDefinition(-1).isPermanent(), "-1 definition is permanent");
        c.equal(0, new EntityStateDefinition(0).defaultDurationTicks(), "definition accepts zero-duration state");
        c.equal(1, new EntityStateDefinition(1).defaultDurationTicks(), "definition accepts one-tick state");
        c.equal(Integer.MAX_VALUE, new EntityStateDefinition(Integer.MAX_VALUE).defaultDurationTicks(), "definition accepts large positive duration");
        c.check(!new EntityStateDefinition(0).isPermanent(), "non-negative definition is not permanent");
        c.expectThrows(IllegalArgumentException.class, () -> new EntityStateDefinition(-2), "definition rejects duration below -1");
        c.expectThrows(IllegalArgumentException.class, () -> new EntityStateDefinition(Integer.MIN_VALUE), "definition rejects Integer.MIN_VALUE");
        c.equal(7, EntityStateDefinition.validateDuration(7), "static validator returns accepted duration");
        c.equal(-1, EntityStateDefinition.validateDuration(-1), "static validator accepts -1");
        c.expectThrows(IllegalArgumentException.class, () -> EntityStateDefinition.validateDuration(-2), "static validator rejects below -1");

        c.check(EntityStateRegistry.get(state("unregistered")).isEmpty(), "unregistered state has no definition");
        c.check(!EntityStateRegistry.isRegistered(state("unregistered")), "unregistered state is not registered");
        EntityStateDefinition alpha = new EntityStateDefinition(40);
        EntityStateDefinition beta = new EntityStateDefinition(-1);
        EntityStateRegistry.register(state("alpha"), alpha);
        EntityStateRegistry.register(state("beta"), beta);
        c.check(EntityStateRegistry.isRegistered(state("alpha")), "registered alpha is visible");
        c.equal(alpha, EntityStateRegistry.get(state("alpha")).orElseThrow(), "registered definition is returned");
        c.equal(beta, EntityStateRegistry.get(state("beta")).orElseThrow(), "second registered definition is returned");
        c.expectThrows(IllegalStateException.class, () -> EntityStateRegistry.register(state("alpha"), beta), "duplicate id registration throws");
        c.equal(alpha, EntityStateRegistry.get(state("alpha")).orElseThrow(), "duplicate registration keeps original definition");
        Map<ResourceLocation, EntityStateDefinition> all = EntityStateRegistry.getAll();
        ArrayList<ResourceLocation> ids = new ArrayList<>(all.keySet());
        c.check(ids.indexOf(state("alpha")) >= 0 && ids.indexOf(state("alpha")) < ids.indexOf(state("beta")), "registry snapshot preserves registration order");
        c.expectThrows(UnsupportedOperationException.class, () -> all.put(state("gamma"), alpha), "registry snapshot is immutable");
        c.expectThrows(NullPointerException.class, () -> EntityStateRegistry.register(null, alpha), "null id registration rejected");
        c.expectThrows(NullPointerException.class, () -> EntityStateRegistry.register(state("null_def"), null), "null definition registration rejected");
        c.expectThrows(NullPointerException.class, () -> EntityStateRegistry.get(null), "null id lookup rejected");
        c.expectThrows(NullPointerException.class, () -> EntityStateRegistry.isRegistered(null), "null id registration check rejected");
    }

    private static CompoundTag nbtEntry(String id, int remainingTicks) {
        CompoundTag entry = new CompoundTag();
        entry.putString("id", id);
        entry.putInt("remainingTicks", remainingTicks);
        return entry;
    }

    private static void persistenceCodec(CheckSupport c) {
        LinkedHashMap<ResourceLocation, Integer> states = new LinkedHashMap<>();
        states.put(state("z_five"), 5);
        states.put(state("a_forever"), -1);
        states.put(state("zero"), 0);
        states.put(state("one"), 1);
        states.put(state("large"), 123456);
        CompoundTag tag = EntityStateNbt.write(states);
        c.equal(EntityStateNbt.DATA_VERSION, tag.getInt("version"), "persisted root carries current data version");
        c.equal(states.size(), tag.getList("states", 10).size(), "persisted root stores every active state");
        Map<ResourceLocation, Integer> decoded = EntityStateNbt.read(tag);
        c.equal(states, decoded, "NBT roundtrip preserves all ids and remaining ticks");
        c.equal(new ArrayList<>(states.keySet()), new ArrayList<>(decoded.keySet()), "NBT roundtrip preserves first-add order");
        c.expectThrows(UnsupportedOperationException.class, () -> decoded.put(state("x"), 1), "decoded state map is immutable");
        c.equal(Map.of(), EntityStateNbt.read(null), "null NBT decodes to empty state map");
        CompoundTag emptyTag = EntityStateNbt.write(Map.of());
        c.equal(Map.of(), EntityStateNbt.read(emptyTag), "empty written state map decodes to empty");
        c.equal(Map.of(), EntityStateNbt.read(new CompoundTag()), "missing version decodes to empty");
        CompoundTag wrongVersion = EntityStateNbt.write(states);
        wrongVersion.putInt("version", EntityStateNbt.DATA_VERSION + 1);
        c.equal(Map.of(), EntityStateNbt.read(wrongVersion), "future data version decodes to empty");
        CompoundTag wrongType = new CompoundTag();
        wrongType.putInt("version", EntityStateNbt.DATA_VERSION);
        ListTag stringList = new ListTag();
        stringList.add(StringTag.valueOf("not-a-compound"));
        wrongType.put("states", stringList);
        c.equal(Map.of(), EntityStateNbt.read(wrongType), "states list of wrong element type decodes to empty");

        CompoundTag raw = new CompoundTag();
        raw.putInt("version", EntityStateNbt.DATA_VERSION);
        ListTag list = new ListTag();
        list.add(nbtEntry(state("unknown_mod_state").toString(), 9));
        list.add(nbtEntry(state("alpha").toString(), 4));
        list.add(nbtEntry(state("alpha").toString(), 99));
        list.add(nbtEntry(state("beta").toString(), -2));
        list.add(nbtEntry("somatics_check:BAD ID", 3));
        CompoundTag missingRemaining = new CompoundTag();
        missingRemaining.putString("id", state("negative_missing").toString());
        list.add(missingRemaining);
        CompoundTag missingId = new CompoundTag();
        missingId.putInt("remainingTicks", 5);
        list.add(missingId);
        raw.put("states", list);
        Map<ResourceLocation, Integer> tolerant = EntityStateNbt.read(raw);
        c.equal(Map.of(state("unknown_mod_state"), 9, state("alpha"), 4), tolerant, "decoder keeps syntactically valid states, first duplicate wins, invalid entries dropped");
        c.equal(2, tolerant.size(), "tolerant decode kept only expected valid states");
        c.expectThrows(IllegalArgumentException.class, () -> EntityStateNbt.write(Map.of(state("bad"), -2)), "writer rejects remaining below -1");
        c.expectThrows(NullPointerException.class, () -> EntityStateNbt.write(null), "writer rejects null map");
        LinkedHashMap<ResourceLocation, Integer> nullKey = new LinkedHashMap<>();
        nullKey.put(null, 1);
        c.expectThrows(NullPointerException.class, () -> EntityStateNbt.write(nullKey), "writer rejects null state id");
        LinkedHashMap<ResourceLocation, Integer> nullValue = new LinkedHashMap<>();
        nullValue.put(state("null_value"), null);
        c.expectThrows(NullPointerException.class, () -> EntityStateNbt.write(nullValue), "writer rejects null remaining value");
    }

    private static void syncPacketCodec(CheckSupport c) {
        LinkedHashMap<ResourceLocation, Integer> states = new LinkedHashMap<>();
        states.put(state("z"), 12);
        states.put(state("perm"), -1);
        states.put(state("zero"), 0);
        EntityStateSyncPacket packet = new EntityStateSyncPacket(42, states);
        c.equal(42, packet.entityId(), "packet exposes entity id");
        c.equal(states, packet.states(), "packet copies state map");
        states.put(state("after"), 5);
        c.check(!packet.states().containsKey(state("after")), "packet state map is defensively copied");
        c.expectThrows(UnsupportedOperationException.class, () -> packet.states().put(state("injected"), 1), "packet state map is immutable");
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buffer);
            EntityStateSyncPacket decoded = EntityStateSyncPacket.decode(buffer);
            c.equal(42, decoded.entityId(), "packet roundtrip preserves entity id");
            c.equal(packet.states(), decoded.states(), "packet roundtrip preserves states and remaining values");
            c.equal(new ArrayList<>(packet.states().keySet()), new ArrayList<>(decoded.states().keySet()), "packet roundtrip preserves first-add order");
            c.equal(0, buffer.readableBytes(), "packet decode consumes all encoded bytes");
        } finally {
            buffer.release();
        }
        EntityStateSyncPacket empty = new EntityStateSyncPacket(7, Map.of());
        FriendlyByteBuf emptyBuffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            empty.encode(emptyBuffer);
            EntityStateSyncPacket decodedEmpty = EntityStateSyncPacket.decode(emptyBuffer);
            c.equal(7, decodedEmpty.entityId(), "empty snapshot roundtrip preserves entity id");
            c.check(decodedEmpty.states().isEmpty(), "empty snapshot roundtrip yields empty map");
        } finally {
            emptyBuffer.release();
        }
        FriendlyByteBuf badSize = new FriendlyByteBuf(Unpooled.buffer());
        try {
            badSize.writeVarInt(1);
            badSize.writeVarInt(EntityStateSyncPacket.MAX_STATES + 1);
            c.expectThrows(IllegalArgumentException.class, () -> EntityStateSyncPacket.decode(badSize), "packet rejects oversized snapshot count");
        } finally {
            badSize.release();
        }
        FriendlyByteBuf negativeSize = new FriendlyByteBuf(Unpooled.buffer());
        try {
            negativeSize.writeVarInt(1);
            negativeSize.writeVarInt(-1);
            c.expectThrows(IllegalArgumentException.class, () -> EntityStateSyncPacket.decode(negativeSize), "packet rejects negative snapshot count");
        } finally {
            negativeSize.release();
        }
        FriendlyByteBuf badDuration = new FriendlyByteBuf(Unpooled.buffer());
        try {
            badDuration.writeVarInt(1);
            badDuration.writeVarInt(1);
            badDuration.writeResourceLocation(state("bad"));
            badDuration.writeVarInt(-2);
            c.expectThrows(IllegalArgumentException.class, () -> EntityStateSyncPacket.decode(badDuration), "packet rejects remaining ticks below -1");
        } finally {
            badDuration.release();
        }
        c.expectThrows(IllegalArgumentException.class, () -> new EntityStateSyncPacket(1, Map.of(state("bad"), -2)), "packet constructor rejects invalid remaining ticks");
        c.expectThrows(NullPointerException.class, () -> new EntityStateSyncPacket(1, null), "packet constructor rejects null states");
    }

    private static void clientCountdown(CheckSupport c) {
        int entity = 9001;
        int other = 9002;
        EntityStateClientCache.clearAll();
        c.equal(Map.of(), EntityStateClientCache.snapshot(entity), "client cache empty after clear");
        c.check(!EntityStateClientCache.has(entity, state("timed")), "client cache does not report missing state");
        c.equal(OptionalInt.empty(), EntityStateClientCache.getRemaining(entity, state("timed")), "client cache missing remaining is empty");
        c.check(EntityStateClientCache.trackedEntityIds().isEmpty(), "client cache tracks no entity initially");
        LinkedHashMap<ResourceLocation, Integer> snapshot = new LinkedHashMap<>();
        snapshot.put(state("five"), 5);
        snapshot.put(state("two"), 2);
        snapshot.put(state("one"), 1);
        snapshot.put(state("zero"), 0);
        snapshot.put(state("forever"), -1);
        EntityStateClientCache.replace(entity, snapshot);
        snapshot.put(state("late"), 9);
        c.check(!EntityStateClientCache.has(entity, state("late")), "client replace defensively copies snapshot");
        c.equal(List.of(state("five"), state("two"), state("one"), state("zero"), state("forever")), new ArrayList<>(EntityStateClientCache.snapshot(entity).keySet()), "client cache preserves snapshot order");
        c.check(EntityStateClientCache.has(entity, state("forever")), "client cache reports permanent state");
        c.equal(OptionalInt.of(-1), EntityStateClientCache.getRemaining(entity, state("forever")), "client permanent remaining is -1");
        c.check(EntityStateClientCache.trackedEntityIds().contains(entity), "client cache tracks entity after replacement");
        c.expectThrows(UnsupportedOperationException.class, () -> EntityStateClientCache.snapshot(entity).put(state("inject"), 1), "client snapshot is immutable");
        EntityStateClientCache.replace(other, Map.of(state("other"), 2));
        c.equal(1, EntityStateClientCache.snapshot(other).size(), "second client entity has independent state cache");

        EntityStateClientCache.tickCountdown();
        c.equal(OptionalInt.of(4), EntityStateClientCache.getRemaining(entity, state("five")), "client local countdown decrements five to four");
        c.equal(OptionalInt.of(1), EntityStateClientCache.getRemaining(entity, state("two")), "client local countdown decrements two to one");
        c.check(!EntityStateClientCache.has(entity, state("one")), "one-tick client state removed on first tick end");
        c.check(!EntityStateClientCache.has(entity, state("zero")), "zero-tick client state removed on first tick end");
        c.equal(OptionalInt.of(-1), EntityStateClientCache.getRemaining(entity, state("forever")), "client permanent state never decrements");
        c.equal(OptionalInt.of(1), EntityStateClientCache.getRemaining(other, state("other")), "second entity countdown independent");
        EntityStateClientCache.tickCountdown();
        c.check(!EntityStateClientCache.has(entity, state("two")), "client two-tick state is removed at second tick end");
        c.check(!EntityStateClientCache.has(other, state("other")), "second entity timed state removed at its second tick end");
        c.equal(List.of(state("five"), state("forever")), new ArrayList<>(EntityStateClientCache.snapshot(entity).keySet()), "expired entries are removed from client snapshot preserving survivors order");
        for (int i = 0; i < 3; i++) {
            EntityStateClientCache.tickCountdown();
        }
        c.check(!EntityStateClientCache.has(entity, state("five")), "client five-tick state removed after five local tick ends");
        c.check(EntityStateClientCache.has(entity, state("forever")), "client permanent state survives all timed states");
        c.equal(OptionalInt.of(-1), EntityStateClientCache.getRemaining(entity, state("forever")), "client permanent state remains -1 after many ticks");
        c.check(!EntityStateClientCache.trackedEntityIds().contains(other), "empty client entity removed from tracked ids after expiry");

        EntityStateClientCache.replace(entity, Map.of(state("five"), 2));
        c.check(!EntityStateClientCache.has(entity, state("forever")), "server snapshot replacement removes states absent from snapshot");
        c.equal(OptionalInt.of(2), EntityStateClientCache.getRemaining(entity, state("five")), "server snapshot replacement resets remaining ticks and overrides local estimate");
        c.expectThrows(IllegalArgumentException.class, () -> EntityStateClientCache.replace(entity, Map.of(state("bad"), -2)), "client cache rejects invalid snapshot without replacing");
        c.equal(OptionalInt.of(2), EntityStateClientCache.getRemaining(entity, state("five")), "invalid snapshot leaves previous client cache intact");
        EntityStateClientCache.replace(entity, Map.of());
        c.check(!EntityStateClientCache.trackedEntityIds().contains(entity), "empty server snapshot clears client entity cache");
        EntityStateClientCache.replace(entity, Map.of(state("a"), 2));
        EntityStateClientCache.replace(other, Map.of(state("other"), 1));
        EntityStateClientCache.removeEntity(entity);
        c.check(!EntityStateClientCache.trackedEntityIds().contains(entity), "removeEntity drops target cache");
        c.equal(Map.of(), EntityStateClientCache.snapshot(entity), "removeEntity empties snapshot");
        c.check(EntityStateClientCache.trackedEntityIds().contains(other), "removeEntity keeps other targets");
        EntityStateClientCache.clearAll();
        c.check(EntityStateClientCache.trackedEntityIds().isEmpty(), "clearAll empties client cache");
        c.equal(Map.of(), EntityStateClientCache.snapshot(other), "clearAll removes other target snapshots");
    }
}