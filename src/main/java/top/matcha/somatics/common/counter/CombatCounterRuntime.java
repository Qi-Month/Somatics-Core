package top.matcha.somatics.common.counter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.counter.CombatCounterDefinition;
import top.matcha.somatics.api.counter.CombatCounterRegistry;
import top.matcha.somatics.api.counter.CombatCounterState;
import top.matcha.somatics.api.counter.CombatCounterTrigger;
import top.matcha.somatics.api.counter.CounterGainRule;
import top.matcha.somatics.api.counter.CounterGainSource;
import top.matcha.somatics.api.counter.CounterScope;
import top.matcha.somatics.api.counter.PartRuleContext;
import top.matcha.somatics.api.counter.PartRuleRegistry;
import top.matcha.somatics.api.counter.ThresholdRule;
import top.matcha.somatics.api.damage.AilmentTriggeredEvent;
import top.matcha.somatics.api.damage.AccumulationThresholdEvent;
import top.matcha.somatics.api.damage.ResolutionContext;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.parts.PartBrokenEvent;
import top.matcha.somatics.api.parts.PartQueryApi;
import top.matcha.somatics.api.parts.PartSnapshot;
import top.matcha.somatics.common.modifier.ModifierRuntime;
import top.matcha.somatics.common.network.SomaticsNetwork;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CombatCounterRuntime {
	public static final String PERSISTENT_KEY = "somatics_core:combat_counters";
	private static final int CALIBRATION_INTERVAL = 20;
	private static final ResourceLocation API_SOURCE = SomaticsCore.loadResource("counter_api");

	private static final CombatCounterStore STORE = new CombatCounterStore();
	private static final Map<UUID, LivingEntity> TRACKED = new HashMap<>();
	private static long tickCounter;

	private CombatCounterRuntime() {
	}

	// 返回服务端计数器内存账本.
	public static CombatCounterStore store() {
		return STORE;
	}

	// 返回默认 API 来源标识.
	public static ResourceLocation apiSource() {
		return API_SOURCE;
	}

	// 管线 ACCUMULATION 核心：按注册定义处理命中积蓄, 不直接调用状态或硬直.
	public static void applyDamageAccumulations(ResolutionContext context) {
		Objects.requireNonNull(context, "context");
		LivingEntity target = context.target();
		if (target == null || target.level() == null || target.level().isClientSide()) {
			return;
		}
		if (context.isShieldTarget() || target.isRemoved() || !target.isAlive()) {
			return;
		}
		ensureHydrated(target);
		UUID targetId = target.getUUID();
		boolean preview = context.isPreview();
		List<ModifierEntry> statModifiers = context.request().targetInput().statModifiers();
		Map<ResourceLocation, Float> inputs = context.accumulationContributions();
		boolean anyChanged = false;
		for (Map.Entry<ResourceLocation, CombatCounterDefinition> entry : orderedDefinitions()) {
			ResourceLocation counterId = entry.getKey();
			CombatCounterDefinition definition = entry.getValue();
			if (definition.scope() == CounterScope.PART && (context.partId() == null || context.broken() || context.severed())) {
				continue;
			}
			PartRuleContext ruleContext = new PartRuleContext(targetId, target, target.getType(), context, context.partId(), context.partTags(), counterId, preview);
			if (!PartRuleRegistry.allows(counterId, ruleContext)) {
				continue;
			}
			float delta = calculateDamageGain(definition, counterId, inputs, context);
			if (delta <= 0.0F) {
				continue;
			}
			ResourceLocation partId = definition.scope() == CounterScope.PART ? context.partId() : null;
			CombatCounterEngine.TriggerListener listener = new CombatCounterEngine.TriggerListener() {
				// 发布阈值达成事件.
				@Override
				public void thresholdReached(CombatCounterTrigger trigger) {
					if (!preview) {
						context.postAccumulationEvent(new AccumulationThresholdEvent(context, target, null, trigger));
					}
				}

				// 发布可取消的异常触发事件并返回是否放行.
				@Override
				public boolean ailmentTriggered(CombatCounterTrigger trigger) {
					if (preview) {
						return true;
					}
					AilmentTriggeredEvent event = new AilmentTriggeredEvent(context, target, null, trigger);
					context.postAccumulationEvent(event);
					return !event.isCanceled();
				}
			};
			CombatCounterEngine.ApplyResult result = CombatCounterEngine.apply(STORE, targetId, partId, counterId, definition, delta, statModifiers, preview, listener);
			context.recordAccumulationResult(counterId, result.valueAfter());
			if (result.triggeredAilment() != null) {
				context.recordTriggeredAilment(result.triggeredAilment());
			}
			if (!preview && result.changed()) {
				TRACKED.put(targetId, target);
				anyChanged = true;
			}
		}
		if (!preview && anyChanged) {
			refreshTracked(target);
			persist(target);
			syncNow(target);
		}
	}

	// 按定义优先级与注册顺序返回全部计数器定义.
	private static List<Map.Entry<ResourceLocation, CombatCounterDefinition>> orderedDefinitions() {
		List<Map.Entry<ResourceLocation, CombatCounterDefinition>> entries = new ArrayList<>(CombatCounterRegistry.getAll().entrySet());
		entries.sort(Comparator.comparingInt((entry) -> {
			return entry.getValue().priority();
		}));
		return entries;
	}

	// 按积蓄增益规则汇总本次命中的计数器增量.
	private static float calculateDamageGain(CombatCounterDefinition definition, ResourceLocation counterId, Map<ResourceLocation, Float> packetInputs, ResolutionContext context) {
		double total = 0.0D;
		for (CounterGainRule rule : definition.gainRules()) {
			double sourceAmount = 0.0D;
			switch (rule.source()) {
				case PACKET_CONTRIBUTION:
					sourceAmount = packetInputs.getOrDefault(counterId, 0.0F);
					break;
				case BASE_DAMAGE:
					sourceAmount = sumRawDamage(context);
					break;
				case ACCEPTED_DAMAGE:
					sourceAmount = context.totalFinalDamage();
					break;
				case EFFECTIVE_DAMAGE:
					sourceAmount = context.totalHealthDamage();
					break;
				case FIXED:
					sourceAmount = 1.0D;
					break;
				default:
					sourceAmount = 0.0D;
					break;
			}
			if (!Double.isFinite(sourceAmount) || sourceAmount <= 0.0D) {
				continue;
			}
			double contribution = sourceAmount * rule.scale() + rule.fixed();
			if (Double.isFinite(contribution) && contribution > 0.0D) {
				total += contribution;
			}
		}
		if (!Double.isFinite(total) || total <= 0.0D) {
			return 0.0F;
		}
		return total >= Float.MAX_VALUE ? Float.MAX_VALUE : (float) total;
	}

	// 汇总伤害包全部通道的原始伤害.
	private static double sumRawDamage(ResolutionContext context) {
		double total = 0.0D;
		for (int index = 0; index < context.channels().size(); index++) {
			total += context.channels().get(index).rawDamage();
		}
		return total;
	}

	// 直接增加一个计数器并处理阈值; 未知计数器返回空.
	public static Optional<CombatCounterEngine.ApplyResult> applyDirect(LivingEntity target, @Nullable ResourceLocation partId, ResourceLocation counterId, float amount, ResourceLocation sourceId) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(counterId, "counterId");
		Objects.requireNonNull(sourceId, "sourceId");
		if (!Float.isFinite(amount) || amount < 0.0F) {
			throw new IllegalArgumentException("Accumulation amount must be finite and >= 0, got " + amount);
		}
		if (target.isRemoved() || !target.isAlive()) {
			return Optional.empty();
		}
		CombatCounterDefinition definition = CombatCounterRegistry.get(counterId).orElse(null);
		if (definition == null) {
			SomaticsCore.LOGGER.warn("Ignoring accumulation for unregistered counter {}", counterId);
			return Optional.empty();
		}
		validateScope(definition, partId);
		ensureHydrated(target);
		UUID targetId = target.getUUID();
		SetFloatAndTags part = resolvePart(target, partId, definition);
		if (definition.scope() == CounterScope.PART && part == null) {
			return Optional.empty();
		}
		PartRuleContext ruleContext = new PartRuleContext(targetId, target, target.getType(), null, partId, part == null ? java.util.Set.of() : part.tags(), counterId, false);
		float delta = PartRuleRegistry.allows(counterId, ruleContext) ? amount : 0.0F;
		List<ModifierEntry> modifiers = ModifierRuntime.defenseStore().getModifiers(targetId);
		CombatCounterEngine.TriggerListener listener = new CombatCounterEngine.TriggerListener() {
			// 发布阈值达成事件.
			@Override
			public void thresholdReached(CombatCounterTrigger trigger) {
				MinecraftForge.EVENT_BUS.post(new AccumulationThresholdEvent(null, target, sourceId, trigger));
			}

			// 发布可取消的异常触发事件.
			@Override
			public boolean ailmentTriggered(CombatCounterTrigger trigger) {
				AilmentTriggeredEvent event = new AilmentTriggeredEvent(null, target, sourceId, trigger);
				MinecraftForge.EVENT_BUS.post(event);
				return !event.isCanceled();
			}
		};
		CombatCounterEngine.ApplyResult result = CombatCounterEngine.apply(STORE, targetId, definition.scope() == CounterScope.PART ? partId : null, counterId, definition, delta, modifiers, false, listener);
		if (result.changed()) {
			refreshTracked(target);
			persist(target);
			syncNow(target);
			if (!target.level().isClientSide()) {
				top.matcha.somatics.common.parts.CombatPhaseRuntime.evaluate(target);
			}
		}
		return Optional.of(result);
	}

	// 在服务端读取计数器状态, 不存在时返回定义初始值.
	public static CombatCounterState stateOf(LivingEntity target, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(counterId, "counterId");
		CombatCounterDefinition definition = CombatCounterRegistry.get(counterId).orElseThrow(() -> {
			return new IllegalArgumentException("Unregistered combat counter id '" + counterId + "'");
		});
		validateScope(definition, partId);
		ensureHydrated(target);
		CombatCounterState raw = STORE.get(target.getUUID(), definition.scope() == CounterScope.PART ? partId : null, counterId).orElse(null);
		float value = raw == null ? definition.initialValue() : raw.value();
		int layers = raw == null ? 0 : raw.resistanceLayers();
		int delay = raw == null ? definition.decayDelayTicks() : raw.decayDelayRemaining();
		List<Float> thresholds = new ArrayList<>(definition.thresholds().size());
		List<ModifierEntry> modifiers = ModifierRuntime.defenseStore().getModifiers(target.getUUID());
		for (ThresholdRule rule : definition.thresholds()) {
			thresholds.add(CombatCounterEngine.effectiveThreshold(counterId, rule, layers, modifiers));
		}
		return new CombatCounterState(definition.scope(), definition.scope() == CounterScope.PART ? partId : null, counterId, value, layers, delay, thresholds);
	}

	// 返回目标全部计数器状态, 附带当前服务端修正器链算出的有效阈值.
	public static List<CombatCounterState> snapshotWithThresholds(LivingEntity target) {
		Objects.requireNonNull(target, "target");
		ensureHydrated(target);
		List<CombatCounterState> rawStates = STORE.snapshot(target.getUUID());
		if (rawStates.isEmpty()) {
			return List.of();
		}
		List<CombatCounterState> result = new ArrayList<>(rawStates.size());
		List<ModifierEntry> modifiers = ModifierRuntime.defenseStore().getModifiers(target.getUUID());
		for (CombatCounterState raw : rawStates) {
			CombatCounterDefinition definition = CombatCounterRegistry.get(raw.counterId()).orElse(null);
			if (definition == null) {
				continue;
			}
			List<Float> thresholds = new ArrayList<>(definition.thresholds().size());
			for (ThresholdRule rule : definition.thresholds()) {
				thresholds.add(CombatCounterEngine.effectiveThreshold(raw.counterId(), rule, raw.resistanceLayers(), modifiers));
			}
			result.add(new CombatCounterState(raw.scope(), raw.partId(), raw.counterId(), raw.value(), raw.resistanceLayers(), raw.decayDelayRemaining(), thresholds));
		}
		if (result.isEmpty()) {
			return List.of();
		}
		return List.copyOf(result);
	}

	// 直接设置当前值而不触发阈值, 保留抗性层数.
	public static void setValue(LivingEntity target, @Nullable ResourceLocation partId, ResourceLocation counterId, float value) {
		CombatCounterDefinition definition = requireDefinition(counterId);
		validateScope(definition, partId);
		if (!Float.isFinite(value) || value < 0.0F) {
			throw new IllegalArgumentException("Counter value must be finite and >= 0, got " + value);
		}
		ensureHydrated(target);
		UUID targetId = target.getUUID();
		ResourceLocation keyPart = definition.scope() == CounterScope.PART ? partId : null;
		if (definition.scope() == CounterScope.PART && resolvePart(target, partId, definition) == null) {
			return;
		}
		CombatCounterState existing = STORE.get(targetId, keyPart, counterId).orElse(null);
		int layers = existing == null ? 0 : existing.resistanceLayers();
		int delay = existing == null ? definition.decayDelayTicks() : existing.decayDelayRemaining();
		float clamped = Math.min(definition.maxValue(), value);
		STORE.put(targetId, keyPart, counterId, clamped, layers, delay, definition);
		TRACKED.put(targetId, target);
		persist(target);
		syncNow(target);
	}

	// 仅重置当前值到定义初始值, 保留抗性层数.
	public static void resetValue(LivingEntity target, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		CombatCounterDefinition definition = requireDefinition(counterId);
		validateScope(definition, partId);
		ensureHydrated(target);
		UUID targetId = target.getUUID();
		ResourceLocation keyPart = definition.scope() == CounterScope.PART ? partId : null;
		if (definition.scope() == CounterScope.PART && resolvePart(target, partId, definition) == null) {
			return;
		}
		CombatCounterState existing = STORE.get(targetId, keyPart, counterId).orElse(null);
		int layers = existing == null ? 0 : existing.resistanceLayers();
		STORE.put(targetId, keyPart, counterId, definition.initialValue(), layers, definition.decayDelayTicks(), definition);
		if (STORE.hasAny(targetId)) {
			TRACKED.put(targetId, target);
		} else {
			TRACKED.remove(targetId);
		}
		persist(target);
		syncNow(target);
	}

	// 仅重置抗性层数, 保留当前值与衰减延迟.
	public static void resetResistance(LivingEntity target, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		CombatCounterDefinition definition = requireDefinition(counterId);
		validateScope(definition, partId);
		ensureHydrated(target);
		UUID targetId = target.getUUID();
		ResourceLocation keyPart = definition.scope() == CounterScope.PART ? partId : null;
		CombatCounterState existing = STORE.get(targetId, keyPart, counterId).orElse(null);
		if (existing == null) {
			return;
		}
		STORE.put(targetId, keyPart, counterId, existing.value(), 0, existing.decayDelayRemaining(), definition);
		if (STORE.hasAny(targetId)) {
			TRACKED.put(targetId, target);
		} else {
			TRACKED.remove(targetId);
		}
		persist(target);
		syncNow(target);
	}

	// 清除单个计数器全部值、抗性与延迟.
	public static boolean clearCounter(LivingEntity target, @Nullable ResourceLocation partId, ResourceLocation counterId) {
		CombatCounterDefinition definition = requireDefinition(counterId);
		validateScope(definition, partId);
		ensureHydrated(target);
		UUID targetId = target.getUUID();
		ResourceLocation keyPart = definition.scope() == CounterScope.PART ? partId : null;
		boolean removed = STORE.remove(targetId, keyPart, counterId);
		if (removed) {
			refreshTracked(target);
			persist(target);
			syncNow(target);
		}
		return removed;
	}

	// 清除指定部位全部计数器.
	public static int clearPart(LivingEntity target, ResourceLocation partId) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(partId, "partId");
		ensureHydrated(target);
		int removed = STORE.clearPart(target.getUUID(), partId);
		if (removed > 0) {
			refreshTracked(target);
			persist(target);
			syncNow(target);
		}
		return removed;
	}

	// 清除目标全部实体级与部位级计数器.
	public static int clearAll(LivingEntity target) {
		Objects.requireNonNull(target, "target");
		ensureHydrated(target);
		int removed = STORE.clearTarget(target.getUUID());
		TRACKED.remove(target.getUUID());
		if (removed > 0 || target.getPersistentData().contains(PERSISTENT_KEY)) {
			target.getPersistentData().remove(PERSISTENT_KEY);
			syncNow(target);
		}
		return removed;
	}

	// 返回枚举器要求的已注册定义或抛出参数异常.
	public static CombatCounterDefinition requireDefinition(ResourceLocation counterId) {
		Objects.requireNonNull(counterId, "counterId");
		return CombatCounterRegistry.get(counterId).orElseThrow(() -> {
			return new IllegalArgumentException("Unregistered combat counter id '" + counterId + "'");
		});
	}

	// 校验调用方提供的部位参数与定义作用域一致.
	private static void validateScope(CombatCounterDefinition definition, @Nullable ResourceLocation partId) {
		if (definition.scope() == CounterScope.ENTITY && partId != null) {
			throw new IllegalArgumentException("Entity-scoped counter must not use partId");
		}
		if (definition.scope() == CounterScope.PART && partId == null) {
			throw new IllegalArgumentException("Part-scoped counter requires partId");
		}
	}

	private static @Nullable SetFloatAndTags resolvePart(LivingEntity target, @Nullable ResourceLocation partId, CombatCounterDefinition definition) {
		if (definition.scope() != CounterScope.PART) {
			return null;
		}
		PartSnapshot snapshot = PartQueryApi.getState(target, Objects.requireNonNull(partId, "partId")).orElse(null);
		if (snapshot == null) {
			throw new IllegalArgumentException("Unknown body part '" + partId + "' on target " + target.getUUID());
		}
		return new SetFloatAndTags(snapshot.tags());
	}

	// 读取宿主 NBT 恢复计数器并清理未注册/非法条目.
	public static void onEntityLoadedFromNbt(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		hydrateFromPersistent(entity);
	}

	@SubscribeEvent
	// 实体加入服务端世界时恢复并广播当前计数器快照.
	public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
		if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity entity)) {
			return;
		}
		if (TRACKED.get(entity.getUUID()) != entity) {
			hydrateFromPersistent(entity);
		}
		List<CombatCounterState> snapshot = snapshotWithThresholds(entity);
		if (!snapshot.isEmpty()) {
			SomaticsNetwork.sendCombatCounterSnapshot(entity, snapshot);
		}
	}

	@SubscribeEvent
	// 玩家开始追踪宿主时发送完整计数器快照（含空快照）.
	public static void onStartTracking(PlayerEvent.StartTracking event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		Entity target = event.getTarget();
		if (!(target instanceof LivingEntity host) || host.level() == null || host.level().isClientSide()) {
			return;
		}
		ensureHydrated(host);
		SomaticsNetwork.sendCombatCounterSnapshotTo(player, host, snapshotWithThresholds(host));
	}

	@SubscribeEvent
	// 玩家自身登录后补发完整计数器快照.
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			ensureHydrated(player);
			SomaticsNetwork.sendCombatCounterSnapshotTo(player, player, snapshotWithThresholds(player));
		}
	}

	@SubscribeEvent
	// 玩家重生后向自身补发空或当前计数器快照.
	public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			ensureHydrated(player);
			SomaticsNetwork.sendCombatCounterSnapshotTo(player, player, snapshotWithThresholds(player));
		}
	}

	@SubscribeEvent
	// 死亡时静默清空计数器并广播空快照.
	public static void onLivingDeath(LivingDeathEvent event) {
		LivingEntity entity = event.getEntity();
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		UUID targetId = entity.getUUID();
		STORE.clearTarget(targetId);
		TRACKED.remove(targetId);
		entity.getPersistentData().remove(PERSISTENT_KEY);
		syncNow(entity);
	}

	@SubscribeEvent
	// 部位完全破坏或失活时清除该部位级计数器.
	public static void onPartBroken(PartBrokenEvent event) {
		if (!event.isFullyBroken() && !event.isSevered()) {
			return;
		}
		LivingEntity host = event.getHost();
		if (host.level() == null || host.level().isClientSide()) {
			return;
		}
		clearPart(host, event.getPart().getPartId());
	}

	@SubscribeEvent
	// 实体离开服务端世界时清理内存账本并保留持久化数据.
	public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
		if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity entity)) {
			return;
		}
		STORE.clearTarget(entity.getUUID());
		TRACKED.remove(entity.getUUID());
	}

	@SubscribeEvent
	// 服务器停止时清空内存账本与跟踪表.
	public static void onServerStopped(ServerStoppedEvent event) {
		STORE.clearAll();
		TRACKED.clear();
		tickCounter = 0L;
	}

	@SubscribeEvent
	// 服务端 tick 末推进衰减, 持久化变化并定时校准同步.
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		CombatCounterStore.TickOutcome outcome = STORE.tick(CombatCounterRegistry.getAll());
		for (UUID targetId : outcome.changedTargets()) {
			LivingEntity entity = TRACKED.get(targetId);
			if (entity != null && !entity.isRemoved() && !entity.level().isClientSide()) {
				persist(entity);
			}
		}
		for (UUID targetId : outcome.immediateSyncTargets()) {
			LivingEntity entity = TRACKED.get(targetId);
			if (entity != null && !entity.isRemoved()) {
				refreshTracked(entity);
				syncNow(entity);
			}
		}
		if (!outcome.changedTargets().isEmpty()) {
			for (UUID targetId : outcome.changedTargets()) {
				LivingEntity entity = TRACKED.get(targetId);
				if (entity != null && !STORE.hasAny(targetId)) {
					TRACKED.remove(targetId);
				}
			}
		}
		tickCounter++;
		if (tickCounter % CALIBRATION_INTERVAL == 0L) {
			List<LivingEntity> tracked = new ArrayList<>(TRACKED.values());
			for (LivingEntity entity : tracked) {
				if (entity != null && !entity.isRemoved() && !entity.level().isClientSide()) {
					syncNow(entity);
				}
			}
		}
	}

	private static void ensureHydrated(LivingEntity entity) {
		if (TRACKED.get(entity.getUUID()) != entity) {
			hydrateFromPersistent(entity);
		}
	}

	private static void hydrateFromPersistent(LivingEntity entity) {
		UUID targetId = entity.getUUID();
		CompoundTag persistent = entity.getPersistentData();
		List<CombatCounterState> saved = persistent.contains(PERSISTENT_KEY, Tag.TAG_COMPOUND) ? CombatCounterNbt.read(persistent.getCompound(PERSISTENT_KEY)) : List.of();
		List<CombatCounterState> valid = new ArrayList<>();
		List<ModifierEntry> modifiers = ModifierRuntime.defenseStore().getModifiers(targetId);
		for (CombatCounterState state : saved) {
			CombatCounterDefinition definition = CombatCounterRegistry.get(state.counterId()).orElse(null);
			if (definition == null || definition.scope() != state.scope()) {
				continue;
			}
			float value = Math.min(definition.maxValue(), Math.max(0.0F, state.value()));
			int layers = Math.min(definition.maxResistanceLayers(), Math.max(0, state.resistanceLayers()));
			int delay = Math.min(definition.decayDelayTicks(), Math.max(0, state.decayDelayRemaining()));
			List<Float> thresholds = new ArrayList<>(definition.thresholds().size());
			for (ThresholdRule rule : definition.thresholds()) {
				thresholds.add(CombatCounterEngine.effectiveThreshold(state.counterId(), rule, layers, modifiers));
			}
			valid.add(new CombatCounterState(state.scope(), state.partId(), state.counterId(), value, layers, delay, thresholds));
		}
		STORE.replaceTarget(targetId, valid);
		if (valid.isEmpty()) {
			persistent.remove(PERSISTENT_KEY);
			TRACKED.remove(targetId);
		} else {
			persistent.put(PERSISTENT_KEY, CombatCounterNbt.write(valid));
			TRACKED.put(targetId, entity);
		}
	}

	private static void persist(LivingEntity entity) {
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		List<CombatCounterState> snapshot = STORE.snapshot(entity.getUUID());
		if (snapshot.isEmpty()) {
			entity.getPersistentData().remove(PERSISTENT_KEY);
		} else {
			entity.getPersistentData().put(PERSISTENT_KEY, CombatCounterNbt.write(snapshot));
		}
	}

	private static void refreshTracked(LivingEntity entity) {
		if (STORE.hasAny(entity.getUUID())) {
			TRACKED.put(entity.getUUID(), entity);
		} else {
			TRACKED.remove(entity.getUUID());
		}
	}

	private static void syncNow(LivingEntity entity) {
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		SomaticsNetwork.sendCombatCounterSnapshot(entity, snapshotWithThresholds(entity));
	}

	private static class SetFloatAndTags {
		private final java.util.Set<ResourceLocation> tags;

		private SetFloatAndTags(java.util.Set<ResourceLocation> tags) {
			this.tags = tags;
		}

		private java.util.Set<ResourceLocation> tags() {
			return tags;
		}
	}
}