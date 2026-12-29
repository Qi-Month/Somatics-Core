package top.matcha.somatics.api.shield;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.damage.AttackForm;
import top.matcha.somatics.api.damage.DamageChannelDefinition;
import top.matcha.somatics.api.damage.DamageChannelEntry;
import top.matcha.somatics.api.damage.DamageChannelKind;
import top.matcha.somatics.api.damage.DamageChannelRegistry;
import top.matcha.somatics.api.damage.DamagePacket;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class ShieldFilter {
	private final Set<ResourceLocation> channels;
	private final Set<DamageChannelKind> kinds;
	private final Set<ResourceLocation> elements;
	private final Set<ResourceLocation> damageTypeTags;
	private final Set<AttackForm> attackForms;
	private final Set<ResourceLocation> attackTraits;

	public static final ShieldFilter ALL = new ShieldFilter(Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), Set.of());

	// 免伤屏障的命中匹配条件.
	public ShieldFilter(Set<ResourceLocation> channels, Set<DamageChannelKind> kinds, Set<ResourceLocation> elements, Set<ResourceLocation> damageTypeTags, Set<AttackForm> attackForms, Set<ResourceLocation> attackTraits) {
		channels = copyIds(channels, "channels");
		kinds = copyKinds(kinds, "kinds");
		elements = copyIds(elements, "elements");
		damageTypeTags = copyIds(damageTypeTags, "damageTypeTags");
		attackForms = copyForms(attackForms, "attackForms");
		attackTraits = copyIds(attackTraits, "attackTraits");

		this.channels = channels;
		this.kinds = kinds;
		this.elements = elements;
		this.damageTypeTags = damageTypeTags;
		this.attackForms = attackForms;
		this.attackTraits = attackTraits;
	}

	// 判断一次命中是否满足本筛选条件.
	public boolean matches(DamagePacket packet) {
		Objects.requireNonNull(packet, "packet");
		if (!attackForms.isEmpty() && !attackForms.contains(packet.attackForm())) {
			return false;
		}
		if (!attackTraits.isEmpty() && Collections.disjoint(attackTraits, packet.attackTraits())) {
			return false;
		}
		boolean hasChannelCriteria = !channels.isEmpty() || !kinds.isEmpty()
				|| !elements.isEmpty() || !damageTypeTags.isEmpty();
		if (!hasChannelCriteria) {
			return true;
		}
		for (DamageChannelEntry entry : packet.channels()) {
			if (matchesChannel(entry)) {
				return true;
			}
		}
		return false;
	}

	private boolean matchesChannel(DamageChannelEntry entry) {
		if (!channels.isEmpty() && !channels.contains(entry.channelId())) {
			return false;
		}
		if (!damageTypeTags.isEmpty() && !damageTypeTags.contains(entry.damageTypeTag())) {
			return false;
		}
		if (!elements.isEmpty()) {
			ResourceLocation element = entry.effectiveElementId();
			if (element == null || !elements.contains(element)) {
				return false;
			}
		}
		if (!kinds.isEmpty()) {
			DamageChannelDefinition definition = DamageChannelRegistry.get(entry.channelId()).orElse(null);
			if (definition == null || !kinds.contains(definition.kind())) {
				return false;
			}
		}
		return true;
	}

	private static Set<ResourceLocation> copyIds(Set<ResourceLocation> source, String name) {
		Objects.requireNonNull(source, name);
		Set<ResourceLocation> copy = new LinkedHashSet<>();
		for (ResourceLocation id : source) {
			copy.add(Objects.requireNonNull(id, name + " element"));
		}
		return Collections.unmodifiableSet(copy);
	}

	private static Set<DamageChannelKind> copyKinds(Set<DamageChannelKind> source, String name) {
		Objects.requireNonNull(source, name);
		Set<DamageChannelKind> copy = EnumSet.noneOf(DamageChannelKind.class);
		for (DamageChannelKind kind : source) {
			copy.add(Objects.requireNonNull(kind, name + " element"));
		}
		return Collections.unmodifiableSet(copy);
	}

	private static Set<AttackForm> copyForms(Set<AttackForm> source, String name) {
		Objects.requireNonNull(source, name);
		Set<AttackForm> copy = EnumSet.noneOf(AttackForm.class);
		for (AttackForm form : source) {
			copy.add(Objects.requireNonNull(form, name + " element"));
		}
		return Collections.unmodifiableSet(copy);
	}
}