package top.matcha.somatics.client;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.common.parts.CombatPhaseClientCache;

public class ClientCombatPhaseCache {
	// 禁止实例化客户端阶段访问器.
	private ClientCombatPhaseCache() {
	}

	// 返回指定网络实体 id 的同步阶段.
	public static @Nullable ResourceLocation get(int entityId) {
		return CombatPhaseClientCache.get(entityId);
	}
}