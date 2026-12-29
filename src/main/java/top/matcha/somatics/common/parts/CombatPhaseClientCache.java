package top.matcha.somatics.common.parts;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public class CombatPhaseClientCache {
	private static final Map<Integer, ResourceLocation> PHASES = new HashMap<>();

	// 禁止实例化客户端阶段缓存.
	private CombatPhaseClientCache() {
	}

	// 用服务端阶段快照替换或清除客户端记录.
	public static synchronized void replace(int entityId, @Nullable ResourceLocation phaseId) {
		if (phaseId == null) {
			PHASES.remove(entityId);
		} else {
			PHASES.put(entityId, phaseId);
		}
	}

	// 返回客户端缓存的阶段 id.
	public static synchronized @Nullable ResourceLocation get(int entityId) {
		return PHASES.get(entityId);
	}

	// 清理指定实体缓存.
	public static synchronized void removeEntity(int entityId) {
		PHASES.remove(entityId);
	}

	// 清空全部客户端阶段缓存.
	public static synchronized void clearAll() {
		PHASES.clear();
	}
}