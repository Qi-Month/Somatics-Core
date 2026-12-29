package top.matcha.somatics.common.shield;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import top.matcha.somatics.api.shield.DurabilityShieldSpec;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ImmunityShieldSpec;
import top.matcha.somatics.api.shield.ImmunityShieldState;
import top.matcha.somatics.api.shield.ShieldState;

public class ShieldClientCache {
	private static final Map<Integer, ShieldState> STATES = new HashMap<>();

	// 禁止实例化客户端护盾缓存.
	private ShieldClientCache() {
	}

	// 用服务端完整快照替换客户端护盾状态.
	public static synchronized void replace(int entityId, CompoundTag root) {
		ShieldNbt.PersistedShield data = ShieldNbt.read(root);
		ShieldState state = data == null ? null : ShieldRuntime.restoreState(data);
		if (state == null) {
			STATES.remove(entityId);
		} else {
			STATES.put(entityId, state);
		}
	}

	// 返回客户端缓存的护盾状态.
	public static synchronized ShieldState get(int entityId) {
		return STATES.get(entityId);
	}

	// 客户端 tick 本地递减护盾剩余时长.
	public static synchronized void tickCountdown() {
		Iterator<Map.Entry<Integer, ShieldState>> iterator = STATES.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<Integer, ShieldState> entry = iterator.next();
			ShieldState state = entry.getValue();
			int remaining = state.remainingTicks();
			if (remaining < 0) {
				continue;
			}
			if (remaining <= 1) {
				iterator.remove();
				continue;
			}
			if (state instanceof DurabilityShieldState durability) {
				DurabilityShieldSpec spec = durability.spec();
				entry.setValue(new DurabilityShieldState(spec, remaining - 1, durability.remainingDurability()));
			} else if (state instanceof ImmunityShieldState immunity) {
				ImmunityShieldSpec spec = immunity.spec();
				entry.setValue(new ImmunityShieldState(spec, remaining - 1));
			}
		}
	}

	// 清理指定实体缓存.
	public static synchronized void removeEntity(int entityId) {
		STATES.remove(entityId);
	}

	// 清空全部客户端护盾缓存.
	public static synchronized void clearAll() {
		STATES.clear();
	}
}