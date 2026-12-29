package top.matcha.somatics.api.shield;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import top.matcha.somatics.common.shield.ShieldRuntime;

import java.util.*;

public class DamageShieldApi {
	// 为目标添加唯一的一层护盾；目标已有护盾时抛出 IllegalStateExcepti…
	public static void addShield(LivingEntity target, ShieldSpec spec) {
		requireServerTarget(target);
		Objects.requireNonNull(spec, "spec");
		ShieldRuntime.ensureHydrated(target);
		ShieldRuntime.store().add(target.getUUID(), spec);
		MinecraftForge.EVENT_BUS.post(new ShieldCreatedEvent(target, spec));
		ShieldRuntime.onChanged(target);
	}

	// 按已注册模板与默认时长为目标添加护盾.
	public static void addShield(LivingEntity target, ResourceLocation templateId, ResourceLocation sourceId) {
		requireServerTarget(target);
		ShieldRuntime.addTemplateShield(target, templateId, sourceId, null);
	}

	// 按已注册模板与显式时长为目标添加护盾.
	public static void addShield(LivingEntity target, ResourceLocation templateId, ResourceLocation sourceId,
			int durationTicks) {
		requireServerTarget(target);
		ShieldRuntime.addTemplateShield(target, templateId, sourceId, durationTicks);
	}

	// 移除指定目标上指定来源的护盾（状态退出或手动驱散时调用）.
	public static boolean removeShield(LivingEntity target, ResourceLocation sourceId) {
		requireServerTarget(target);
		Objects.requireNonNull(sourceId, "sourceId");
		ShieldRuntime.ensureHydrated(target);
		boolean removed = ShieldRuntime.store().remove(target.getUUID(), sourceId);
		if (removed) {
			ShieldRuntime.onChanged(target);
		}
		return removed;
	}

	// 清除目标当前护盾（不校验来源）.
	public static boolean clearShield(LivingEntity target) {
		requireServerTarget(target);
		ShieldRuntime.ensureHydrated(target);
		boolean removed = ShieldRuntime.store().clearTarget(target.getUUID());
		if (removed) {
			ShieldRuntime.onChanged(target);
		}
		return removed;
	}

	// 查询目标当前护盾快照.
	public static Optional<ShieldState> getShield(LivingEntity target) {
		requireServerTarget(target);
		ShieldRuntime.ensureHydrated(target);
		return ShieldRuntime.store().get(target.getUUID());
	}

	// 返回目标当前护盾的不可变列表（单层模型下大小为 0 或 1）.
	public static List<ShieldState> getShields(LivingEntity target) {
		requireServerTarget(target);
		ShieldRuntime.ensureHydrated(target);
		Optional<ShieldState> state = ShieldRuntime.store().get(target.getUUID());
		return state.map(List::of).orElseGet(List::of);
	}

	// 查询目标是否持有护盾.
	public static boolean hasShield(LivingEntity target) {
		requireServerTarget(target);
		ShieldRuntime.ensureHydrated(target);
		return ShieldRuntime.store().has(target.getUUID());
	}

	// 查询指定来源的耐久护盾剩余耐久.
	public static OptionalDouble getRemaining(LivingEntity target, ResourceLocation sourceId) {
		requireServerTarget(target);
		Objects.requireNonNull(sourceId, "sourceId");
		ShieldRuntime.ensureHydrated(target);
		return ShieldRuntime.store().getRemaining(target.getUUID(), sourceId);
	}

	// 解析当前耐久护盾的世界空间碰撞箱.
	public static List<AABB> getHitboxes(LivingEntity target, float partialTick) {
		requireServerTarget(target);
		ShieldRuntime.ensureHydrated(target);
		if (!Float.isFinite(partialTick)) {
			throw new IllegalArgumentException("partialTick must be finite, got " + partialTick);
		}
		Optional<ShieldState> state = ShieldRuntime.store().get(target.getUUID());
		if (state.isEmpty() || !(state.get() instanceof DurabilityShieldState durability)) {
			return List.of();
		}
		DurabilityShieldSpec spec = durability.spec();
		AABB[] boxes = spec.positioner().resolve(target, partialTick);
		if (boxes == null || boxes.length != spec.boxCount()) {
			throw new IllegalStateException("Shield positioner for " + spec.sourceId()
					+ " must return exactly " + spec.boxCount() + " boxes");
		}
		List<AABB> snapshot = new ArrayList<>(boxes.length);
		for (int index = 0; index < boxes.length; index++) {
			AABB box = boxes[index];
			if (box == null || !isFinite(box)) {
				throw new IllegalStateException("Shield positioner for " + spec.sourceId()
						+ " returned an invalid box at index " + index);
			}
			snapshot.add(box);
		}
		return List.copyOf(snapshot);
	}

	// 对目标当前耐久护盾结算一次命中伤害；耐久归零时立即移除护盾.
	public static Optional<DurabilityHitResult> applyDurabilityDamage(LivingEntity target, double damage) {
		requireServerTarget(target);
		ShieldRuntime.ensureHydrated(target);
		Optional<ShieldState> before = ShieldRuntime.store().get(target.getUUID());
		if (before.isEmpty() || !(before.get() instanceof DurabilityShieldState durability)) {
			return ShieldRuntime.store().damageDurability(target.getUUID(), damage);
		}
		double remainingBefore = durability.remainingDurability();
		Optional<DurabilityHitResult> result = ShieldRuntime.store().damageDurability(target.getUUID(), damage);
		if (result.isPresent()) {
			MinecraftForge.EVENT_BUS.post(new ShieldHitEvent(target, durability.spec(), remainingBefore, result.get()));
			if (result.get().broken()) {
				MinecraftForge.EVENT_BUS.post(new ShieldBrokenEvent(target, durability.spec(), remainingBefore, result.get()));
			}
			ShieldRuntime.onChanged(target);
		}
		return result;
	}

	private static boolean isFinite(AABB box) {
		return Double.isFinite(box.minX) && Double.isFinite(box.minY) && Double.isFinite(box.minZ)
				&& Double.isFinite(box.maxX) && Double.isFinite(box.maxY) && Double.isFinite(box.maxZ);
	}

	private static void requireServerTarget(LivingEntity target) {
		Objects.requireNonNull(target, "target");
		if (target.level().isClientSide()) {
			throw new IllegalStateException("Shields are stored server-side only");
		}
	}
}