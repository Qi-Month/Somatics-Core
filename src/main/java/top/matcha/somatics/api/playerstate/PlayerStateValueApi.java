package top.matcha.somatics.api.playerstate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import top.matcha.somatics.api.modifier.DefenseModifierApi;
import top.matcha.somatics.api.modifier.ModifierKeys;
import top.matcha.somatics.api.modifier.ModifierOperation;
import top.matcha.somatics.common.modifier.ModifierRuntime;
import top.matcha.somatics.common.playerstate.PlayerStateValueClientCache;
import top.matcha.somatics.common.playerstate.PlayerStateValueRuntime;

public class PlayerStateValueApi {

	private PlayerStateValueApi() {
	}

	// 返回玩家指定状态值 id 是否已注册.
	public static boolean isRegistered(ResourceLocation valueId) {
		return PlayerStateValueRegistry.isRegistered(valueId);
	}

	// 查询玩家指定状态值当前值，客户端读取同步缓存.
	public static int get(Player target, ResourceLocation valueId) {
		Objects.requireNonNull(target, "target");
		PlayerStateValueDefinition definition = requireDefinition(valueId);
		if (target.level() != null && target.level().isClientSide()) {
			return PlayerStateValueClientCache.get(target.getId(), valueId)
					.map(PlayerStateValueSnapshot::value).orElse(definition.initialValue());
		}
		ServerPlayer player = requireServerPlayer(target);
		return PlayerStateValueRuntime.currentValue(player, valueId, definition);
	}

	// 查询玩家指定状态值当前有效上限.
	public static int getEffectiveMax(Player target, ResourceLocation valueId) {
		Objects.requireNonNull(target, "target");
		PlayerStateValueDefinition definition = requireDefinition(valueId);
		if (target.level() != null && target.level().isClientSide()) {
			return PlayerStateValueClientCache.get(target.getId(), valueId)
					.map(PlayerStateValueSnapshot::effectiveMax).orElse(definition.baseMax());
		}
		ServerPlayer player = requireServerPlayer(target);
		PlayerStateValueRuntime.ensureHydrated(player);
		return PlayerStateValueRuntime.effectiveMax(player, valueId, definition);
	}

	// 返回玩家指定状态值的不可变快照.
	public static PlayerStateValueSnapshot getSnapshot(Player target, ResourceLocation valueId) {
		Objects.requireNonNull(target, "target");
		PlayerStateValueDefinition definition = requireDefinition(valueId);
		if (target.level() != null && target.level().isClientSide()) {
			return PlayerStateValueClientCache.get(target.getId(), valueId).orElseGet(() -> {
				return new PlayerStateValueSnapshot(valueId, definition.initialValue(), definition.baseMax());
			});
		}
		ServerPlayer player = requireServerPlayer(target);
		return PlayerStateValueRuntime.snapshot(player, valueId, definition);
	}

	// 返回玩家全部已注册状态值的有序不可变快照.
	public static Map<ResourceLocation, PlayerStateValueSnapshot> getAllSnapshots(Player target) {
		Objects.requireNonNull(target, "target");
		if (target.level() != null && target.level().isClientSide()) {
			Map<ResourceLocation, PlayerStateValueSnapshot> cached = PlayerStateValueClientCache.snapshot(target.getId());
			if (!cached.isEmpty()) {
				return cached;
			}
			Map<ResourceLocation, PlayerStateValueSnapshot> defaults = new LinkedHashMap<>();
			for (Map.Entry<ResourceLocation, PlayerStateValueDefinition> entry : PlayerStateValueRegistry.getAll().entrySet()) {
				PlayerStateValueDefinition definition = entry.getValue();
				defaults.put(entry.getKey(), new PlayerStateValueSnapshot(entry.getKey(), definition.initialValue(),
						definition.baseMax()));
			}
			return Collections.unmodifiableMap(defaults);
		}
		ServerPlayer player = requireServerPlayer(target);
		return PlayerStateValueRuntime.snapshots(player);
	}

	// 增加玩家状态值并返回实际变化量.
	public static int add(Player target, ResourceLocation valueId, int amount, ResourceLocation sourceId) {
		ServerPlayer player = requireServerPlayer(target);
		Objects.requireNonNull(sourceId, "sourceId");
		requireDefinition(valueId);
		return PlayerStateValueRuntime.add(player, valueId, amount, sourceId);
	}

	// 恢复玩家状态值并返回实际变化量.
	public static int recover(Player target, ResourceLocation valueId, int amount, ResourceLocation sourceId) {
		ServerPlayer player = requireServerPlayer(target);
		Objects.requireNonNull(sourceId, "sourceId");
		requireDefinition(valueId);
		return PlayerStateValueRuntime.recover(player, valueId, amount, sourceId);
	}

	// 消耗玩家状态值，不足时返回 false 且不修改.
	public static boolean consume(Player target, ResourceLocation valueId, int amount, ResourceLocation sourceId) {
		ServerPlayer player = requireServerPlayer(target);
		Objects.requireNonNull(sourceId, "sourceId");
		requireDefinition(valueId);
		return PlayerStateValueRuntime.consume(player, valueId, amount, sourceId);
	}

	// 设置玩家状态值，超过有效上限时夹取.
	public static int set(Player target, ResourceLocation valueId, int value, ResourceLocation sourceId) {
		ServerPlayer player = requireServerPlayer(target);
		Objects.requireNonNull(sourceId, "sourceId");
		requireDefinition(valueId);
		return PlayerStateValueRuntime.setValue(player, valueId, value, sourceId);
	}

	// 将玩家指定状态值重置为定义初值.
	public static int reset(Player target, ResourceLocation valueId, ResourceLocation sourceId) {
		ServerPlayer player = requireServerPlayer(target);
		Objects.requireNonNull(sourceId, "sourceId");
		requireDefinition(valueId);
		return PlayerStateValueRuntime.resetValue(player, valueId, sourceId);
	}

	// 将玩家全部状态值重置为定义初值.
	public static void resetAll(Player target, ResourceLocation sourceId) {
		ServerPlayer player = requireServerPlayer(target);
		Objects.requireNonNull(sourceId, "sourceId");
		PlayerStateValueRuntime.resetAll(player, sourceId, PlayerStateChangeCause.RESET);
	}

	// 为玩家状态值添加临时有效上限修正器.
	public static void addMaxModifier(Player target, ResourceLocation valueId, ResourceLocation sourceId,
			ModifierOperation operation, double value, int durationTicks) {
		addMaxModifier(target, valueId, sourceId, operation, value, 0, durationTicks);
	}

	// 为玩家状态值添加带优先级的临时有效上限修正器.
	public static void addMaxModifier(Player target, ResourceLocation valueId, ResourceLocation sourceId,
			ModifierOperation operation, double value, int priority, int durationTicks) {
		ServerPlayer player = requireServerPlayer(target);
		Objects.requireNonNull(sourceId, "sourceId");
		Objects.requireNonNull(operation, "operation");
		requireDefinition(valueId);
		DefenseModifierApi.add(sourceId, player, ModifierKeys.playerStateMaxKey(valueId), operation, value, priority,
				durationTicks);
		PlayerStateValueRuntime.reconcileMax(player);
	}

	// 移除玩家状态值的指定来源上限修正器.
	public static boolean removeMaxModifier(Player target, ResourceLocation valueId, ResourceLocation sourceId) {
		ServerPlayer player = requireServerPlayer(target);
		Objects.requireNonNull(sourceId, "sourceId");
		requireDefinition(valueId);
		boolean removed = DefenseModifierApi.remove(sourceId, player, ModifierKeys.playerStateMaxKey(valueId));
		if (removed) {
			PlayerStateValueRuntime.reconcileMax(player);
		}
		return removed;
	}

	// 返回玩家指定状态值定义，未注册时抛异常.
	private static PlayerStateValueDefinition requireDefinition(ResourceLocation valueId) {
		Objects.requireNonNull(valueId, "valueId");
		return PlayerStateValueRegistry.get(valueId).orElseThrow(() -> {
			return new IllegalArgumentException("Unregistered player state value id '" + valueId + "'");
		});
	}

	// 校验写操作只能在服务端由 ServerPlayer 发起.
	private static ServerPlayer requireServerPlayer(Player target) {
		Objects.requireNonNull(target, "target");
		if (target.level() == null || target.level().isClientSide()) {
			throw new IllegalStateException("Player state values are server-authoritative and cannot be changed on the client");
		}
		if (!(target instanceof ServerPlayer player)) {
			throw new IllegalArgumentException("Player state value mutations require a ServerPlayer");
		}
		return player;
	}
}