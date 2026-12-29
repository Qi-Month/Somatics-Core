package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.api.modifier.ModifierChain;
import top.matcha.somatics.api.parts.PartBreakApi;
import top.matcha.somatics.api.shield.DurabilityHitResult;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ImmunityShieldState;
import top.matcha.somatics.api.shield.ShieldBrokenEvent;
import top.matcha.somatics.api.shield.ShieldHitEvent;
import top.matcha.somatics.api.shield.ShieldRicochetEvent;
import top.matcha.somatics.api.shield.ShieldResolver;
import top.matcha.somatics.api.shield.ShieldState;
import top.matcha.somatics.api.shield.ShieldType;
import top.matcha.somatics.api.stagger.StaggerCalculator;
import top.matcha.somatics.api.stagger.StaggerResolution;
import top.matcha.somatics.common.counter.CombatCounterRuntime;
import top.matcha.somatics.common.damage.DamageHealthApplier;
import top.matcha.somatics.common.parts.PartAttachment;
import top.matcha.somatics.common.parts.PartAttachments;
import top.matcha.somatics.common.parts.CombatPhaseRuntime;
import top.matcha.somatics.common.parts.HealthThresholdRuntime;
import top.matcha.somatics.common.parts.PartBreakRuntime;
import top.matcha.somatics.common.stagger.StaggerRuntime;

public class DamageResolutionPipeline {

	private static final Set<ResolutionStage> EXTERNAL_STAGES = EnumSet.of(
			ResolutionStage.DAMAGE_MODIFIER, ResolutionStage.DEFLECTION, ResolutionStage.SHIELD,
			ResolutionStage.STAGGER, ResolutionStage.ACCUMULATION, ResolutionStage.PART_BREAK);
	private static final Map<ResolutionStage, List<RegisteredHandler>> HANDLERS =
			new EnumMap<>(ResolutionStage.class);
	private static final Object HOST_SCOPE = new Object();

	private DamageResolutionPipeline() {
	}

	// 注册一个阶段处理器.
	public static synchronized void registerHandler(ResolutionStage stage, int priority, ResolutionHandler handler) {
		Objects.requireNonNull(stage, "stage");
		Objects.requireNonNull(handler, "handler");
		if (!EXTERNAL_STAGES.contains(stage)) {
			throw new UnsupportedOperationException("Stage " + stage + " does not accept external ResolutionHandler");
		}
		HANDLERS.computeIfAbsent(stage, (key) -> {
			return new ArrayList<>();
		}).add(new RegisteredHandler(priority, handler, stage));
	}

	// 清除全部外部处理器（仅供自检隔离使用；运行期不应调用）.
	static synchronized void clearHandlersForTests() {
		HANDLERS.clear();
	}

	// 返回指定阶段已注册处理器的有序快照.
	public static synchronized List<ResolutionHandler> handlersFor(ResolutionStage stage) {
		Objects.requireNonNull(stage, "stage");
		List<RegisteredHandler> registered = HANDLERS.get(stage);
		if (registered == null || registered.isEmpty()) {
			return List.of();
		}
		List<RegisteredHandler> sorted = new ArrayList<>(registered);
		sorted.sort(Comparator.comparingInt(RegisteredHandler::priority));
		List<ResolutionHandler> handlers = new ArrayList<>(sorted.size());
		for (RegisteredHandler entry : sorted) {
			handlers.add(entry.handler());
		}
		return List.copyOf(handlers);
	}

	private static synchronized List<RegisteredHandler> registeredFor(ResolutionStage stage) {
		List<RegisteredHandler> registered = HANDLERS.get(stage);
		if (registered == null || registered.isEmpty()) {
			return List.of();
		}
		List<RegisteredHandler> sorted = new ArrayList<>(registered);
		sorted.sort(Comparator.comparingInt(RegisteredHandler::priority));
		return sorted;
	}

	// 执行一次受击结算（纯 Java 引擎）.
	public static HitReceipt run(ResolutionContext context, long gameTime, DamageDedupeTable dedupeTable,
								 DamageEventPublisher publisher) {
		Objects.requireNonNull(context, "context");
		Objects.requireNonNull(dedupeTable, "dedupeTable");
		Objects.requireNonNull(publisher, "publisher");
		context.setPublisher(publisher);
		boolean preview = context.isPreview();

		context.currentStage = ResolutionStage.RECEIVE;
		if (!preview) {
			context.cancelAllowed = true;
			DamageReceiveEvent receiveEvent = new DamageReceiveEvent(context);
			context.postEvent(receiveEvent);
			context.cancelAllowed = false;
			if (receiveEvent.isCanceled() || context.cancelled) {
				return ResolutionContext.zeroReceipt(ResolutionOutcome.CANCELLED, true, false, null,
						DamageResultFlags.CANCELLED);
			}
		}

		context.currentStage = ResolutionStage.DEDUPLICATE;
		if (!preview) {
			Object dedupeKey = context.originalPacket().dedupeKey() != null
					? context.originalPacket().dedupeKey() : context.originalPacket();
			if (!dedupeTable.register(gameTime, dedupeKey, context.targetId(), scopeFor(context))) {
				return ResolutionContext.zeroReceipt(ResolutionOutcome.DUPLICATE, true, false, null,
						DamageResultFlags.DUPLICATE);
			}
		}

		if (!preview) {
			context.calculatingWindow = true;
			context.cancelAllowed = true;
			DamageCalculatingEvent calculatingEvent = new DamageCalculatingEvent(context);
			context.postEvent(calculatingEvent);
			context.calculatingWindow = false;
			context.cancelAllowed = false;
			if (calculatingEvent.isCanceled() || context.cancelled) {
				return ResolutionContext.zeroReceipt(ResolutionOutcome.CANCELLED, true, false, null,
						DamageResultFlags.CANCELLED);
			}
		}

		runStage(context, ResolutionStage.HITZONE, () -> {
			hitzoneCore(context);
		});
		runStage(context, ResolutionStage.DEFENSE, () -> {
			defenseCore(context);
		});
		runStage(context, ResolutionStage.ELEMENT_RESISTANCE, () -> {
			resistanceCore(context);
		});
		runStage(context, ResolutionStage.DAMAGE_MODIFIER, () -> {
			damageModifierCore(context);
		});
		for (ResolutionChannel channel : context.channelList()) {
			channel.setAfterModifiers(channel.currentDamage());
		}
		runStage(context, ResolutionStage.DEFLECTION, () -> {
		});
		if (context.deflected) {
			context.flags.add(DamageResultFlags.DEFLECTED);
			context.postEvent(new DamageDeflectedEvent(context));
		}

		runStage(context, ResolutionStage.SHIELD, () -> {
			shieldCore(context);
		});
		if (context.shieldInvalidated || context.shieldBypassedNoTarget) {
			for (ResolutionChannel channel : context.channelList()) {
				channel.setFinalDamageCore(0);
			}
			context.totalFinalDamage = 0;
			context.totalHealthDamage = 0.0F;
			context.invalidated = !preview;
			return finish(context, preview ? ResolutionOutcome.PREVIEW : ResolutionOutcome.INVALIDATED);
		}

		context.currentStage = ResolutionStage.FINAL_DAMAGE;
		for (ResolutionChannel channel : context.channelList()) {
			channel.setFinalDamageCore(DamageCalculator.roundFinalDamage(channel.currentDamage()));
		}
		if (!preview) {
			context.calculatedWindow = true;
			context.cancelAllowed = true;
			DamageCalculatedEvent calculatedEvent = new DamageCalculatedEvent(context);
			context.postEvent(calculatedEvent);
			context.calculatedWindow = false;
			context.cancelAllowed = false;
			if (calculatedEvent.isCanceled() || context.cancelled) {
				return ResolutionContext.zeroReceipt(ResolutionOutcome.CANCELLED, true, false, null,
						DamageResultFlags.CANCELLED);
			}
		}
		int total = context.sumFinalDamage();
		if (context.shieldHit) {
			DurabilityShieldState shield = context.durabilityShieldState();
			if (shield == null) {
				throw new IllegalStateException("Durability shield target lost its shield state");
			}
			double remainingBefore = shield.remainingDurability();
			DurabilityHitResult hit = ShieldResolver.applyDurabilityDamage(shield, total);
			context.shieldDurabilityDamage = hit.damageApplied();
			context.shieldOverkill = hit.overkill();
			context.shieldRemainingDurability = hit.remainingDurability();
			context.shieldBroken = hit.broken();
			context.totalFinalDamage = 0;
			context.totalHealthDamage = 0.0F;
			if (hit.broken()) {
				context.flags.add(DamageResultFlags.SHIELD_BROKEN);
			}
			if (!preview) {
				if (context.target() != null && context.level() != null) {
					top.matcha.somatics.common.shield.ShieldRuntime.store()
							.damageDurability(context.targetId(), total);
					top.matcha.somatics.common.shield.ShieldRuntime.onChanged(context.target());
				}
				context.postEvent(new ShieldHitEvent(context.targetId(), context.target(), shield.spec(),
						remainingBefore, hit));
				if (hit.broken()) {
					context.postEvent(new ShieldBrokenEvent(context.targetId(), context.target(), shield.spec(),
							remainingBefore, hit));
				}
			}
			return finish(context, preview ? ResolutionOutcome.PREVIEW : ResolutionOutcome.SETTLED);
		}

		context.currentStage = ResolutionStage.DURABILITY_HEALTH;
		context.totalFinalDamage = total;
		if (!preview && context.target() != null && context.level() != null) {
			commitDurabilityAndHealth(context, total);
		} else {
			context.totalHealthDamage = (float) total;
		}

		runStage(context, ResolutionStage.STAGGER, () -> {
			staggerCore(context);
		});
		StaggerResolution pendingStagger = context.staggerResolution();
		if (pendingStagger != null) {
			if (!preview && pendingStagger.applied() && context.target() != null && context.level() != null) {
				StaggerRuntime.commit(context.target(), StaggerRuntime.DAMAGE_SOURCE, pendingStagger);
			}
			if (pendingStagger.resisted()) {
				context.flags.add(DamageResultFlags.STAGGER_RESISTED);
			}
			if (pendingStagger.knockbackOnly()) {
				context.flags.add(DamageResultFlags.KNOCKBACK_ONLY);
			}
		}
		if (context.staggerLevel() != null) {
			context.postEvent(new DamageStaggerEvent(context));
		}

		context.prepareAccumulationInputs();
		runStage(context, ResolutionStage.ACCUMULATION, () -> {
			CombatCounterRuntime.applyDamageAccumulations(context);
			context.accumulationCoreDone = true;
		});

		runStage(context, ResolutionStage.PART_BREAK, () -> {
			PartBreakRuntime.process(context);
		});
		if (!context.isPreview() && context.target() != null && !context.target().isRemoved() && context.target().isAlive()) {
			CombatPhaseRuntime.evaluate(context.target());
		}
		if (total == 0) {
			context.flags.add(DamageResultFlags.ZERO_DAMAGE);
		}
		return finish(context, preview ? ResolutionOutcome.PREVIEW : ResolutionOutcome.SETTLED);
	}

	private static void staggerCore(ResolutionContext context) {
		if (context.target() != null && (context.target().isRemoved() || !context.target().isAlive())) {
			context.pendingStagger = null;
			context.staggerLevel = null;
			return;
		}
		ImpactSpec impact = context.originalPacket().impact();
		if (impact == null) {
			return;
		}
		StaggerResolution resolution = StaggerCalculator.calculate(impact,
				context.request().targetInput().statModifiers());
		context.pendingStagger = resolution;
		context.staggerLevel = resolution.hardStagger() ? resolution.level() : null;
	}

	private static void commitDurabilityAndHealth(ResolutionContext context, int total) {
		LivingEntity target = context.target();
		ServerLevel level = context.level();
		DamagePacket packet = context.originalPacket();
		DamageSource eventSource = DamageHealthApplier.eventSource(level, packet);
		if (context.hitPart() != null) {
			PartAttachment attachment = PartAttachments.get(target);
			if (attachment != null) {
				float durabilityDamage = PartBreakApi.durabilityDamage(context, (float) total);
				PartAttachment.DamageCommit commit = attachment.commitDamage(context.hitPart(), durabilityDamage,
						eventSource);
				context.stageAfter = commit.stageAfter();
				context.broken = commit.broken();
				context.severed = commit.severed();
			}
		}
		float previousHealth = target.getHealth();
		context.totalHealthDamage = DamageHealthApplier.applySettledDamage(target, total, packet);
		HealthThresholdRuntime.dispatch(context, previousHealth, target.getHealth());
	}

	private static HitReceipt finish(ResolutionContext context, ResolutionOutcome outcome) {
		context.currentStage = ResolutionStage.RECEIPT;
		HitReceipt receipt = context.buildReceipt(outcome);
		if (!context.isPreview()) {
			context.postEvent(new DamageResolvedEvent(context.targetId(), receipt));
		}
		return receipt;
	}

	private static Object scopeFor(ResolutionContext context) {
		if (context.isShieldTarget()) {
			DurabilityShieldState shield = context.durabilityShieldState();
			return new ShieldScope(shield.spec().sourceId(), context.boxIndex());
		}
		if (context.partId() != null) {
			return context.partId();
		}
		return HOST_SCOPE;
	}

	private static void runStage(ResolutionContext context, ResolutionStage stage, Runnable core) {
		context.currentStage = stage;
		List<RegisteredHandler> handlers = registeredFor(stage);
		for (RegisteredHandler registered : handlers) {
			if (registered.priority() < 0) {
				registered.handler().handle(context);
			}
		}
		core.run();
		for (RegisteredHandler registered : handlers) {
			if (registered.priority() >= 0) {
				registered.handler().handle(context);
			}
		}
	}

	private static void hitzoneCore(ResolutionContext context) {
		for (ResolutionChannel channel : context.channelList()) {
			boolean fixed = channel.hasFlagInternal(DamageFlag.FIXED);
			boolean percent = channel.hasFlagInternal(DamageFlag.PERCENT_MAX_HEALTH);
			boolean skipMitigation = fixed || percent;
			double amount = percent
					? Math.max(0.0D, context.maxHealth()) * channel.rawDamageValue() / 100.0D
					: channel.rawDamageValue();
			requireFinite(amount, "hitzone base", channel.channelId());
			int hitzonePercent = 100;
			if (!skipMitigation && !channel.hasFlagInternal(DamageFlag.IGNORE_HITZONE)) {
				hitzonePercent = context.effectiveHitzone(channel.channelId());
				amount *= hitzonePercent / 100.0D;
			}
			requireFinite(amount, "hitzone step", channel.channelId());
			channel.setHitzonePercent(hitzonePercent);
			channel.setCurrentDamageCore(amount);
			channel.setAfterHitzone(amount);
		}
	}

	private static void defenseCore(ResolutionContext context) {
		double physicalMultiplier = context.physicalDefenseMultiplier();
		for (ResolutionChannel channel : context.channelList()) {
			double amount = channel.currentDamage();
			if (!skipsMitigation(channel) && channel.kind() == DamageChannelKind.PHYSICAL
					&& !channel.hasFlagInternal(DamageFlag.IGNORE_DEFENSE)) {
				amount *= physicalMultiplier;
			}
			requireFinite(amount, "defense step", channel.channelId());
			channel.setCurrentDamageCore(amount);
			channel.setAfterDefense(amount);
		}
	}

	private static void resistanceCore(ResolutionContext context) {
		for (ResolutionChannel channel : context.channelList()) {
			double amount = channel.currentDamage();
			if (!skipsMitigation(channel) && channel.kind() == DamageChannelKind.ELEMENTAL
					&& !channel.hasFlagInternal(DamageFlag.IGNORE_RESISTANCE)) {
				ResourceLocation elementId = channel.elementId();
				if (elementId != null) {
					amount *= context.resistanceMultiplier(elementId);
				}
			}
			requireFinite(amount, "resistance step", channel.channelId());
			channel.setCurrentDamageCore(amount);
			channel.setAfterResistance(amount);
		}
	}

	private static void damageModifierCore(ResolutionContext context) {
		List<top.matcha.somatics.api.modifier.ModifierEntry> damageTaken = context.request().targetInput()
				.damageTakenModifiers();
		for (ResolutionChannel channel : context.channelList()) {
			double amount = ModifierChain.applyForChannel(channel.currentDamage(), damageTaken, channel.kind(),
					channel.channelId(), channel.elementId());
			requireFinite(amount, "damage modifier step", channel.channelId());
			amount = Math.max(0.0D, amount);
			channel.setCurrentDamageCore(amount);
		}
	}

	private static void shieldCore(ResolutionContext context) {
		if (allChannelsIgnoreShield(context)) {
			context.flags.add(DamageResultFlags.SHIELD_BYPASSED);
			if (context.isShieldTarget()) {
				context.shieldBypassedNoTarget = true;
			}
			return;
		}
		if (context.isShieldTarget()) {
			DurabilityShieldState shield = context.durabilityShieldState();
			if (shield == null) {
				throw new IllegalStateException("Durability shield target lost its shield state");
			}
			context.shieldHit = true;
			context.shieldSourceId = shield.spec().sourceId();
			context.shieldType = ShieldType.DURABILITY;
			context.flags.add(DamageResultFlags.SHIELDED);
			return;
		}
		ShieldState shield = context.shieldState();
		if (!(shield instanceof ImmunityShieldState)) {
			return;
		}
		ImmunityShieldState immunity = (ImmunityShieldState) shield;
		DamagePacket packet = context.originalPacket();
		if (!immunity.spec().filter().matches(packet)) {
			return;
		}
		context.shieldInvalidated = true;
		context.shieldSourceId = immunity.spec().sourceId();
		context.shieldType = ShieldType.IMMUNITY;
		context.flags.add(DamageResultFlags.SHIELDED);
		if (packet.attackForm() == AttackForm.PROJECTILE) {
			context.projectileDeflected = true;
			context.projectileDisposition = immunity.spec().projectileDisposition();
			context.flags.add(DamageResultFlags.DEFLECTED);
			context.postEvent(new ShieldRicochetEvent(context.targetId(), context.target(), immunity.spec(), packet,
					context.projectileDisposition));
		}
	}

	private static boolean allChannelsIgnoreShield(ResolutionContext context) {
		for (ResolutionChannel channel : context.channelList()) {
			if (!channel.hasFlagInternal(DamageFlag.IGNORE_SHIELD)) {
				return false;
			}
		}
		return true;
	}

	private static boolean skipsMitigation(ResolutionChannel channel) {
		return channel.hasFlagInternal(DamageFlag.FIXED)
				|| channel.hasFlagInternal(DamageFlag.PERCENT_MAX_HEALTH);
	}

	private static void requireFinite(double value, String stage, ResourceLocation channelId) {
		if (!Double.isFinite(value)) {
			throw new IllegalArgumentException("Damage pipeline produced a non-finite value at "
					+ stage + " for channel " + channelId);
		}
	}

	@Getter
	@Accessors(fluent = true)
	@EqualsAndHashCode
	@ToString
	private static class RegisteredHandler {
		private final int priority;
		private final ResolutionHandler handler;
		private final ResolutionStage stage;

		private RegisteredHandler(int priority, ResolutionHandler handler, ResolutionStage stage) {
			this.priority = priority;
			this.handler = handler;
			this.stage = stage;
		}
	}

	@Getter
	@Accessors(fluent = true)
	@EqualsAndHashCode
	@ToString
	private static class ShieldScope {
		private final ResourceLocation sourceId;
		private final int boxIndex;

		private ShieldScope(ResourceLocation sourceId, int boxIndex) {
			this.sourceId = sourceId;
			this.boxIndex = boxIndex;
		}
	}
}