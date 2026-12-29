package top.matcha.somatics.common.modifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import top.matcha.somatics.api.modifier.ModifierEntry;

public class ModifierClientCache {
	private static final Map<Integer, List<ModifierEntry>> DEFENSE = new HashMap<>();
	private static final Map<Integer, List<ModifierEntry>> DAMAGE = new HashMap<>();

	// 禁止实例化客户端修正器缓存.
	private ModifierClientCache() {
	}

	// 用服务端完整快照替换客户端记录.
	public static synchronized void replace(int entityId, CompoundTag root) {
		List<ModifierEntry> defense = ModifierNbt.readDefense(root);
		List<ModifierEntry> damage = ModifierNbt.readDamage(root);
		if (defense.isEmpty()) {
			DEFENSE.remove(entityId);
		} else {
			DEFENSE.put(entityId, new ArrayList<>(defense));
		}
		if (damage.isEmpty()) {
			DAMAGE.remove(entityId);
		} else {
			DAMAGE.put(entityId, new ArrayList<>(damage));
		}
	}

	// 返回客户端缓存的防御修正器不可变快照.
	public static synchronized List<ModifierEntry> defense(int entityId) {
		return List.copyOf(DEFENSE.getOrDefault(entityId, List.of()));
	}

	// 返回客户端缓存的受伤修正器不可变快照.
	public static synchronized List<ModifierEntry> damage(int entityId) {
		return List.copyOf(DAMAGE.getOrDefault(entityId, List.of()));
	}

	// 客户端 tick 本地递减有限时长条目.
	public static synchronized void tickCountdown() {
		tickMap(DEFENSE);
		tickMap(DAMAGE);
	}

	private static void tickMap(Map<Integer, List<ModifierEntry>> map) {
		Iterator<Map.Entry<Integer, List<ModifierEntry>>> iterator = map.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<Integer, List<ModifierEntry>> mapEntry = iterator.next();
			List<ModifierEntry> current = mapEntry.getValue();
			List<ModifierEntry> next = new ArrayList<>(current.size());
			for (ModifierEntry entry : current) {
				int duration = entry.durationTicks();
				if (duration < 0) {
					next.add(entry);
				} else if (duration > 1) {
					next.add(new ModifierEntry(entry.sourceId(), entry.key(), entry.operation(),
							entry.value(), entry.priority(), duration - 1));
				}
			}
			if (next.isEmpty()) {
				iterator.remove();
			} else {
				mapEntry.setValue(List.copyOf(next));
			}
		}
	}

	// 清理指定实体缓存.
	public static synchronized void removeEntity(int entityId) {
		DEFENSE.remove(entityId);
		DAMAGE.remove(entityId);
	}

	// 清空全部客户端修正器缓存.
	public static synchronized void clearAll() {
		DEFENSE.clear();
		DAMAGE.clear();
	}
}