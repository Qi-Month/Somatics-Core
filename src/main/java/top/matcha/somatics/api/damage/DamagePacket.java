package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class DamagePacket {
	private final @Nullable Entity source;
	private final @Nullable Entity attacker;
	private final List<DamageChannelEntry> channels;
	private final @Nullable ImpactSpec impact;
	private final Map<ResourceLocation, Float> accumulation;
	private final @Nullable HitContext hitContext;
	private final @Nullable DeflectionSpec deflection;
	private final @Nullable Object dedupeKey;
	private final AttackForm attackForm;
	private final Set<ResourceLocation> attackTraits;

	// 受击结算管线的伤害包输入, 由攻击方（MotionValue）或原版伤害适配器构造.
	public DamagePacket(@Nullable Entity source, @Nullable Entity attacker, List<DamageChannelEntry> channels, @Nullable ImpactSpec impact, Map<ResourceLocation, Float> accumulation, @Nullable HitContext hitContext, @Nullable DeflectionSpec deflection, @Nullable Object dedupeKey, AttackForm attackForm, Set<ResourceLocation> attackTraits) {
		Objects.requireNonNull(channels, "channels");
		if (channels.isEmpty()) {
			throw new IllegalArgumentException("DamagePacket must contain at least one damage channel entry");
		}
		List<DamageChannelEntry> channelCopy = new ArrayList<>(channels.size());
		Set<ResourceLocation> seenChannels = new HashSet<>();
		for (int index = 0; index < channels.size(); index++) {
			DamageChannelEntry entry = Objects.requireNonNull(channels.get(index), "channels[" + index + "]");
			if (!seenChannels.add(entry.channelId())) {
				throw new IllegalArgumentException("Duplicate damage channel id in packet: " + entry.channelId());
			}
			channelCopy.add(entry);
		}
		channels = List.copyOf(channelCopy);
		Objects.requireNonNull(accumulation, "accumulation");
		Map<ResourceLocation, Float> accumulationCopy = new LinkedHashMap<>();
		for (Map.Entry<ResourceLocation, Float> entry : accumulation.entrySet()) {
			ResourceLocation key = Objects.requireNonNull(entry.getKey(), "accumulation key");
			Float value = Objects.requireNonNull(entry.getValue(), "accumulation value for " + key);
			if (!Float.isFinite(value) || value < 0.0F) {
				throw new IllegalArgumentException("Accumulation contribution for " + key
						+ " must be finite and >= 0, got " + value);
			}
			accumulationCopy.put(key, value);
		}
		accumulation = Collections.unmodifiableMap(accumulationCopy);
		Objects.requireNonNull(attackForm, "attackForm");
		Objects.requireNonNull(attackTraits, "attackTraits");
		Set<ResourceLocation> traitCopy = new LinkedHashSet<>();
		for (ResourceLocation trait : attackTraits) {
			traitCopy.add(Objects.requireNonNull(trait, "attack trait"));
		}
		attackTraits = Collections.unmodifiableSet(traitCopy);

		this.source = source;
		this.attacker = attacker;
		this.channels = channels;
		this.impact = impact;
		this.accumulation = accumulation;
		this.hitContext = hitContext;
		this.deflection = deflection;
		this.dedupeKey = dedupeKey;
		this.attackForm = attackForm;
		this.attackTraits = attackTraits;
	}

	// 兼容旧构造：未指定攻击形态与攻击特性.
	public DamagePacket(@Nullable Entity source, @Nullable Entity attacker, List<DamageChannelEntry> channels,
						@Nullable ImpactSpec impact, Map<ResourceLocation, Float> accumulation,
						@Nullable HitContext hitContext, @Nullable DeflectionSpec deflection,
						@Nullable Object dedupeKey) {
		this(source, attacker, channels, impact, accumulation, hitContext, deflection, dedupeKey,
				AttackForm.UNSPECIFIED, Set.of());
	}

	// 构造不带冲击, 积蓄, 命中上下文, 弹刀与攻击形态信息的伤害包.
	public static DamagePacket of(@Nullable Entity source, @Nullable Entity attacker,
								  List<DamageChannelEntry> channels, @Nullable Object dedupeKey) {
		return new DamagePacket(source, attacker, channels, null, Map.of(), null, null, dedupeKey,
				AttackForm.UNSPECIFIED, Set.of());
	}

	// 构造带攻击形态与攻击特性的伤害包（冲击, 积蓄, 命中上下文与弹刀均为空）.
	public static DamagePacket of(@Nullable Entity source, @Nullable Entity attacker,
								  List<DamageChannelEntry> channels, @Nullable Object dedupeKey,
								  AttackForm attackForm, Set<ResourceLocation> attackTraits) {
		return new DamagePacket(source, attacker, channels, null, Map.of(), null, null, dedupeKey,
				attackForm, attackTraits);
	}
}