package top.matcha.somatics.common.modifier;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;

/**
 * 本库修正器的运行期账本与服务端维护钩子（tick 末到期推进, 实体死亡/离开世界/服务器停止时清理）.
 *
 * <p>只在服务端权威侧使用. 当前阶段仅内存存储；随实体保存与网络同步在后续步骤补全.</p>
 */
@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ModifierRuntime {
	private static final ModifierStore DEFENSE_STORE = new ModifierStore();
	private static final ModifierStore DAMAGE_TAKEN_STORE = new ModifierStore();

	private ModifierRuntime() {
	}

	/**
	 * 返回防御/耐性修正器账本.
	 *
	 * @return 防御修正账本
	 */
	public static ModifierStore defenseStore() {
		return DEFENSE_STORE;
	}

	/**
	 * 返回受伤修正器账本.
	 *
	 * @return 受伤修正账本
	 */
	public static ModifierStore damageTakenStore() {
		return DAMAGE_TAKEN_STORE;
	}

	/**
	 * 服务端 tick 结束时统一递减与清理两个账本的到期计时.
	 *
	 * @param event Forge 服务端 tick 事件
	 */
	@SubscribeEvent
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		DEFENSE_STORE.tick();
		DAMAGE_TAKEN_STORE.tick();
	}

	/**
	 * 宿主死亡时立即清空其全部修正器（不发布事件）.
	 *
	 * @param event Forge 实体死亡事件
	 */
	@SubscribeEvent
	public static void onLivingDeath(LivingDeathEvent event) {
		LivingEntity entity = event.getEntity();
		if (entity.level().isClientSide) {
			return;
		}
		DEFENSE_STORE.clearTarget(entity.getUUID());
		DAMAGE_TAKEN_STORE.clearTarget(entity.getUUID());
	}

	/**
	 * 实体离开服务端世界时清除它的全部修正器, 避免失效记录常驻.
	 *
	 * @param event Forge 实体离开世界事件
	 */
	@SubscribeEvent
	public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
		if (event.getLevel().isClientSide()) {
			return;
		}
		if (!(event.getEntity() instanceof LivingEntity)) {
			return;
		}
		LivingEntity living = (LivingEntity) event.getEntity();
		DEFENSE_STORE.clearTarget(living.getUUID());
		DAMAGE_TAKEN_STORE.clearTarget(living.getUUID());
	}

	/**
	 * 服务器停止时清空全部账本.
	 *
	 * @param event Forge 服务器停止事件
	 */
	@SubscribeEvent
	public static void onServerStopped(ServerStoppedEvent event) {
		DEFENSE_STORE.clearAll();
		DAMAGE_TAKEN_STORE.clearAll();
	}
}