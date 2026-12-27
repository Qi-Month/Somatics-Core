package top.matcha.somatics.api.playerstate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.CheckSupport;

/**
 * 玩家状态值注册层的自检用例.
 */
public final class PlayerStateValueChecks {

    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    private PlayerStateValueChecks() {
    }

    public static int run() {
        CheckSupport c = new CheckSupport();
        definitionRules(c);
        registryReadWrite(c);
        registryRejections(c);
        return c.count();
    }

    private static ResourceLocation nextId(String hint) {
        return ResourceLocation.fromNamespaceAndPath("somatics_core", "playerstate_check/" + hint + "_" + SEQUENCE.incrementAndGet());
    }

    private static void definitionRules(CheckSupport c) {
        PlayerStateValueDefinition zero = new PlayerStateValueDefinition(0, 0);
        c.equal(0, zero.initialValue(), "zero definition initialValue");
        c.equal(0, zero.baseMax(), "zero definition baseMax");

        PlayerStateValueDefinition full = new PlayerStateValueDefinition(150, 150);
        c.equal(150, full.initialValue(), "full definition initialValue");
        c.equal(150, full.baseMax(), "full definition baseMax");

        PlayerStateValueDefinition partial = new PlayerStateValueDefinition(3, 10);
        c.equal(3, partial.initialValue(), "partial definition initialValue");
        c.equal(10, partial.baseMax(), "partial definition baseMax");

        PlayerStateValueDefinition maxInt = new PlayerStateValueDefinition(Integer.MAX_VALUE, Integer.MAX_VALUE);
        c.equal(Integer.MAX_VALUE, maxInt.baseMax(), "integer maximum baseMax is accepted");

        c.expectThrows(IllegalArgumentException.class, () -> new PlayerStateValueDefinition(0, -1),
                "negative baseMax must be rejected");
        c.expectThrows(IllegalArgumentException.class, () -> new PlayerStateValueDefinition(-1, 10),
                "negative initialValue must be rejected");
        c.expectThrows(IllegalArgumentException.class, () -> new PlayerStateValueDefinition(11, 10),
                "initialValue above baseMax must be rejected");
        c.expectThrows(IllegalArgumentException.class, () -> new PlayerStateValueDefinition(1, 0),
                "initialValue 1 with baseMax 0 must be rejected");
        c.expectThrows(IllegalArgumentException.class, () -> new PlayerStateValueDefinition(0, Integer.MIN_VALUE),
                "integer minimum baseMax must be rejected");
        c.expectThrows(IllegalArgumentException.class, () -> new PlayerStateValueDefinition(Integer.MIN_VALUE, 10),
                "integer minimum initialValue must be rejected");
    }

    private static void registryReadWrite(CheckSupport c) {
        ResourceLocation stamina = nextId("stamina");
        ResourceLocation wirebug = nextId("wirebug");
        PlayerStateValueDefinition staminaDefinition = new PlayerStateValueDefinition(100, 100);
        PlayerStateValueDefinition wirebugDefinition = new PlayerStateValueDefinition(1, 2);

        c.check(!PlayerStateValueRegistry.isRegistered(stamina), "fresh id must not be registered yet");
        c.check(PlayerStateValueRegistry.get(stamina).isEmpty(), "unregistered id must return empty");
        c.check(!PlayerStateValueRegistry.getAll().containsKey(stamina), "unregistered id must not appear in getAll");

        PlayerStateValueRegistry.register(stamina, staminaDefinition);
        PlayerStateValueRegistry.register(wirebug, wirebugDefinition);

        c.check(PlayerStateValueRegistry.isRegistered(stamina), "registered id must be reported as registered");
        Optional<PlayerStateValueDefinition> read = PlayerStateValueRegistry.get(stamina);
        c.check(read.isPresent(), "registered id must be readable");
        c.equal(staminaDefinition, read.orElseThrow(), "registered definition must be returned unchanged");
        c.equal(wirebugDefinition, PlayerStateValueRegistry.get(wirebug).orElseThrow(),
                "second definition must be readable");

        Map<ResourceLocation, PlayerStateValueDefinition> snapshot = PlayerStateValueRegistry.getAll();
        c.check(snapshot.containsKey(stamina) && snapshot.containsKey(wirebug),
                "getAll snapshot must contain every registration");
        List<ResourceLocation> order = new ArrayList<>(snapshot.keySet());
        c.check(order.indexOf(stamina) < order.indexOf(wirebug), "getAll must keep registration order");
        c.expectThrows(UnsupportedOperationException.class,
                () -> snapshot.put(nextId("illegal"), new PlayerStateValueDefinition(0, 1)),
                "getAll snapshot must be unmodifiable");
        c.expectThrows(UnsupportedOperationException.class, snapshot::clear,
                "getAll snapshot must not be clearable");

        c.expectThrows(NullPointerException.class,
                () -> PlayerStateValueRegistry.register(null, new PlayerStateValueDefinition(0, 1)),
                "null id must be rejected");
        c.expectThrows(NullPointerException.class,
                () -> PlayerStateValueRegistry.register(nextId("null_definition"), null),
                "null definition must be rejected");
        c.expectThrows(NullPointerException.class, () -> PlayerStateValueRegistry.get(null),
                "get(null) must be rejected");
        c.expectThrows(NullPointerException.class, () -> PlayerStateValueRegistry.isRegistered(null),
                "isRegistered(null) must be rejected");
    }

    private static void registryRejections(CheckSupport c) {
        ResourceLocation id = nextId("duplicate");
        PlayerStateValueDefinition original = new PlayerStateValueDefinition(2, 5);
        PlayerStateValueDefinition replacement = new PlayerStateValueDefinition(4, 9);
        PlayerStateValueRegistry.register(id, original);

        int before = PlayerStateValueRegistry.getAll().size();
        c.expectThrows(IllegalStateException.class, () -> PlayerStateValueRegistry.register(id, replacement),
                "duplicate id must be rejected");
        c.equal(before, PlayerStateValueRegistry.getAll().size(), "rejected duplicate must not change registry size");
        c.equal(original, PlayerStateValueRegistry.get(id).orElseThrow(),
                "rejected duplicate must leave the original definition intact");
    }
}
