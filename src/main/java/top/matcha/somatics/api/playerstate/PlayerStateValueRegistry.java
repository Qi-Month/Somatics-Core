package top.matcha.somatics.api.playerstate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public class PlayerStateValueRegistry {

	private static final Object LOCK = new Object();
	private static final AtomicReference<Map<ResourceLocation, PlayerStateValueDefinition>> REGISTRY =
			new AtomicReference<>(Map.of());

	private PlayerStateValueRegistry() {
	}

	// 登记一个玩家状态值定义.
	public static void register(ResourceLocation id, PlayerStateValueDefinition definition) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(definition, "definition");
		synchronized (LOCK) {
			Map<ResourceLocation, PlayerStateValueDefinition> current = REGISTRY.get();
			if (current.containsKey(id)) {
				throw new IllegalStateException("Duplicate player state value id '" + id + "'");
			}
			Map<ResourceLocation, PlayerStateValueDefinition> next = new LinkedHashMap<>(current);
			next.put(id, definition);
			REGISTRY.set(Collections.unmodifiableMap(next));
		}
	}

	// 按 id 查询玩家状态值定义.
	public static Optional<PlayerStateValueDefinition> get(ResourceLocation id) {
		Objects.requireNonNull(id, "id");
		return Optional.ofNullable(REGISTRY.get().get(id));
	}

	// 判断某 id 是否已注册.
	public static boolean isRegistered(ResourceLocation id) {
		Objects.requireNonNull(id, "id");
		return REGISTRY.get().containsKey(id);
	}

	// 返回当前全部已注册状态值定义的不可变有序快照（按注册顺序）.
	public static Map<ResourceLocation, PlayerStateValueDefinition> getAll() {
		return REGISTRY.get();
	}
}