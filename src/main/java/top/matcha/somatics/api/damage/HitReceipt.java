package top.matcha.somatics.api.damage;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.shield.ProjectileDisposition;
import top.matcha.somatics.api.shield.ShieldType;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class HitReceipt {
	private final ResolutionOutcome outcome;
	private final float finalDamage;
	private final float totalHealthDamage;
	private final boolean invalidated;
	private final @Nullable ResourceLocation partId;
	private final int boxIndex;
	private final Set<ResourceLocation> partTags;
	private final int stageBefore;
	private final int stageAfter;
	private final boolean broken;
	private final boolean severed;
	private final boolean deflected;
	private final @Nullable ImpactLevel staggerLevel;
	private final Map<ResourceLocation, ChannelReceipt> channels;
	private final @Nullable ResourceLocation shieldSourceId;
	private final @Nullable ShieldType shieldType;
	private final boolean shieldInvalidated;
	private final boolean projectileDeflected;
	private final @Nullable ProjectileDisposition projectileDisposition;
	private final boolean shieldHit;
	private final double shieldDurabilityDamage;
	private final double shieldOverkill;
	private final double shieldRemainingDurability;
	private final boolean shieldBroken;
	private final Map<ResourceLocation, Float> accumulations;
	private final Set<ResourceLocation> triggeredStates;
	private final Set<ResourceLocation> flags;

	// 一次受击结算的不可变回执.
	public HitReceipt(ResolutionOutcome outcome, float finalDamage, float totalHealthDamage, boolean invalidated, @Nullable ResourceLocation partId, int boxIndex, Set<ResourceLocation> partTags, int stageBefore, int stageAfter, boolean broken, boolean severed, boolean deflected, @Nullable ImpactLevel staggerLevel, Map<ResourceLocation, ChannelReceipt> channels, @Nullable ResourceLocation shieldSourceId, @Nullable ShieldType shieldType, boolean shieldInvalidated, boolean projectileDeflected, @Nullable ProjectileDisposition projectileDisposition, boolean shieldHit, double shieldDurabilityDamage, double shieldOverkill, double shieldRemainingDurability, boolean shieldBroken, Map<ResourceLocation, Float> accumulations, Set<ResourceLocation> triggeredStates, Set<ResourceLocation> flags) {
		Objects.requireNonNull(outcome, "outcome");
		requireNonNegativeFinite(finalDamage, "finalDamage");
		requireNonNegativeFinite(totalHealthDamage, "totalHealthDamage");
		Objects.requireNonNull(partTags, "partTags");
		Set<ResourceLocation> tagCopy = new LinkedHashSet<>();
		for (ResourceLocation tag : partTags) {
			tagCopy.add(Objects.requireNonNull(tag, "part tag"));
		}
		partTags = Collections.unmodifiableSet(tagCopy);
		Objects.requireNonNull(channels, "channels");
		Map<ResourceLocation, ChannelReceipt> channelCopy = new LinkedHashMap<>();
		for (Map.Entry<ResourceLocation, ChannelReceipt> entry : channels.entrySet()) {
			ResourceLocation key = Objects.requireNonNull(entry.getKey(), "channel receipt key");
			ChannelReceipt value = Objects.requireNonNull(entry.getValue(), "channel receipt value for " + key);
			if (!key.equals(value.channelId())) {
				throw new IllegalArgumentException("Channel receipt key " + key + " does not match " + value.channelId());
			}
			channelCopy.put(key, value);
		}
		channels = Collections.unmodifiableMap(channelCopy);
		requireNonNegativeFinite(shieldDurabilityDamage, "shieldDurabilityDamage");
		requireNonNegativeFinite(shieldOverkill, "shieldOverkill");
		requireNonNegativeFinite(shieldRemainingDurability, "shieldRemainingDurability");
		if (!shieldHit && (shieldDurabilityDamage != 0.0D || shieldOverkill != 0.0D
				|| shieldRemainingDurability != 0.0D || shieldBroken)) {
			throw new IllegalArgumentException("Shield durability fields require shieldHit=true");
		}
		if (projectileDeflected != (projectileDisposition != null)) {
			throw new IllegalArgumentException("projectileDeflected requires matching projectileDisposition");
		}
		Objects.requireNonNull(accumulations, "accumulations");
		Map<ResourceLocation, Float> accumulationCopy = new LinkedHashMap<>();
		for (Map.Entry<ResourceLocation, Float> entry : accumulations.entrySet()) {
			ResourceLocation key = Objects.requireNonNull(entry.getKey(), "accumulation key");
			Float value = Objects.requireNonNull(entry.getValue(), "accumulation value for " + key);
			if (!Float.isFinite(value) || value < 0.0F) {
				throw new IllegalArgumentException("Accumulation result for " + key + " must be finite and >= 0, got " + value);
			}
			accumulationCopy.put(key, value);
		}
		accumulations = Collections.unmodifiableMap(accumulationCopy);
		Objects.requireNonNull(triggeredStates, "triggeredStates");
		Set<ResourceLocation> stateCopy = new LinkedHashSet<>();
		for (ResourceLocation state : triggeredStates) {
			stateCopy.add(Objects.requireNonNull(state, "triggered state"));
		}
		triggeredStates = Collections.unmodifiableSet(stateCopy);
		Objects.requireNonNull(flags, "flags");
		Set<ResourceLocation> flagCopy = new LinkedHashSet<>();
		for (ResourceLocation flag : flags) {
			flagCopy.add(Objects.requireNonNull(flag, "result flag"));
		}
		flags = Collections.unmodifiableSet(flagCopy);

		this.outcome = outcome;
		this.finalDamage = finalDamage;
		this.totalHealthDamage = totalHealthDamage;
		this.invalidated = invalidated;
		this.partId = partId;
		this.boxIndex = boxIndex;
		this.partTags = partTags;
		this.stageBefore = stageBefore;
		this.stageAfter = stageAfter;
		this.broken = broken;
		this.severed = severed;
		this.deflected = deflected;
		this.staggerLevel = staggerLevel;
		this.channels = channels;
		this.shieldSourceId = shieldSourceId;
		this.shieldType = shieldType;
		this.shieldInvalidated = shieldInvalidated;
		this.projectileDeflected = projectileDeflected;
		this.projectileDisposition = projectileDisposition;
		this.shieldHit = shieldHit;
		this.shieldDurabilityDamage = shieldDurabilityDamage;
		this.shieldOverkill = shieldOverkill;
		this.shieldRemainingDurability = shieldRemainingDurability;
		this.shieldBroken = shieldBroken;
		this.accumulations = accumulations;
		this.triggeredStates = triggeredStates;
		this.flags = flags;
	}

	// 返回本次触发的异常标识, 与历史 triggeredStates 字段兼容.
	public Set<ResourceLocation> triggeredAilments() {
		return triggeredStates;
	}

	private static void requireNonNegativeFinite(double value, String name) {
		if (!Double.isFinite(value) || value < 0.0D) {
			throw new IllegalArgumentException(name + " must be finite and >= 0, got " + value);
		}
	}
}