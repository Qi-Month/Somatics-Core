package top.matcha.somatics.api.modifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.damage.DamageChannelKind;

public class ModifierChain {

	private ModifierChain() {
	}

	// 对初始值依次应用一条修正器链.
	public static double apply(double initialValue, Collection<ModifierEntry> modifiers) {
		Objects.requireNonNull(modifiers, "modifiers");
		if (!Double.isFinite(initialValue)) {
			throw new IllegalArgumentException("Modifier chain initial value must be finite, got " + initialValue);
		}
		int size = modifiers.size();
		if (size == 0) {
			return initialValue;
		}
		if (size == 1) {
			ModifierEntry single = Objects.requireNonNull(modifiers.iterator().next(), "modifier");
			return applyOne(initialValue, single);
		}
		List<ModifierEntry> ordered = new ArrayList<>(size);
		for (ModifierEntry modifier : modifiers) {
			ordered.add(Objects.requireNonNull(modifier, "modifier"));
		}
		ordered.sort(Comparator.comparingInt(ModifierEntry::priority));
		double currentValue = initialValue;
		for (ModifierEntry modifier : ordered) {
			currentValue = applyOne(currentValue, modifier);
		}
		return currentValue;
	}

	// 对指定统计键的修正器链求值（仅保留 key 匹配的修正器, 按 priority 稳…
	public static double applyForKey(double initialValue, Collection<ModifierEntry> modifiers, ResourceLocation key) {
		Objects.requireNonNull(modifiers, "modifiers");
		Objects.requireNonNull(key, "key");
		if (!Double.isFinite(initialValue)) {
			throw new IllegalArgumentException("Modifier chain initial value must be finite, got " + initialValue);
		}
		if (modifiers.isEmpty()) {
			return initialValue;
		}
		ModifierEntry single = null;
		List<ModifierEntry> matched = null;
		for (ModifierEntry modifier : modifiers) {
			ModifierEntry entry = Objects.requireNonNull(modifier, "modifier");
			if (!entry.key().equals(key)) {
				continue;
			}
			if (matched != null) {
				matched.add(entry);
			} else if (single == null) {
				single = entry;
			} else {
				matched = new ArrayList<>(4);
				matched.add(single);
				matched.add(entry);
			}
		}
		if (matched == null) {
			return single == null ? initialValue : applyOne(initialValue, single);
		}
		matched.sort(Comparator.comparingInt(ModifierEntry::priority));
		double currentValue = initialValue;
		for (ModifierEntry modifier : matched) {
			currentValue = applyOne(currentValue, modifier);
		}
		return currentValue;
	}

	// 收集匹配项并直接求值：匹配键为 all_damage、类别键、通道 id 与有效 e…
	public static double applyForChannel(double initialValue, Collection<ModifierEntry> modifiers,
										 DamageChannelKind kind, ResourceLocation channelId,
										 @Nullable ResourceLocation elementId) {
		Objects.requireNonNull(modifiers, "modifiers");
		Objects.requireNonNull(kind, "kind");
		Objects.requireNonNull(channelId, "channelId");
		if (!Double.isFinite(initialValue)) {
			throw new IllegalArgumentException("Modifier chain initial value must be finite, got " + initialValue);
		}
		if (modifiers.isEmpty()) {
			return initialValue;
		}
		ResourceLocation allDamage = ModifierKeys.ALL_DAMAGE;
		ResourceLocation kindKey = ModifierKeys.kindKey(kind);
		ModifierEntry single = null;
		List<ModifierEntry> matched = null;
		for (ModifierEntry modifier : modifiers) {
			ModifierEntry entry = Objects.requireNonNull(modifier, "modifier");
			ResourceLocation key = entry.key();
			boolean hit = key.equals(allDamage) || key.equals(kindKey) || key.equals(channelId)
					|| (elementId != null && key.equals(elementId));
			if (!hit) {
				continue;
			}
			if (matched != null) {
				matched.add(entry);
			} else if (single == null) {
				single = entry;
			} else {
				matched = new ArrayList<>(4);
				matched.add(single);
				matched.add(entry);
			}
		}
		if (matched == null) {
			return single == null ? initialValue : applyOne(initialValue, single);
		}
		matched.sort(Comparator.comparingInt(ModifierEntry::priority));
		double currentValue = initialValue;
		for (ModifierEntry modifier : matched) {
			currentValue = applyOne(currentValue, modifier);
		}
		return currentValue;
	}

	private static double applyOne(double currentValue, ModifierEntry modifier) {
		double next = modifier.operation().apply(currentValue, modifier.value());
		if (!Double.isFinite(next)) {
			throw new IllegalArgumentException("Modifier chain produced a non-finite value at source "
					+ modifier.sourceId() + " key " + modifier.key());
		}
		return next;
	}

	// 收集与某个伤害通道匹配的受伤修正器.
	public static List<ModifierEntry> collectForChannel(Collection<ModifierEntry> modifiers, DamageChannelKind kind,
														ResourceLocation channelId, @Nullable ResourceLocation elementId) {
		Objects.requireNonNull(modifiers, "modifiers");
		Objects.requireNonNull(kind, "kind");
		Objects.requireNonNull(channelId, "channelId");
		Set<ResourceLocation> matchedKeys = new HashSet<>();
		matchedKeys.add(ModifierKeys.ALL_DAMAGE);
		matchedKeys.add(ModifierKeys.kindKey(kind));
		matchedKeys.add(channelId);
		if (elementId != null) {
			matchedKeys.add(elementId);
		}
		List<ModifierEntry> matched = new ArrayList<>();
		for (ModifierEntry modifier : modifiers) {
			ModifierEntry entry = Objects.requireNonNull(modifier, "modifier");
			if (matchedKeys.contains(entry.key())) {
				matched.add(entry);
			}
		}
		return List.copyOf(matched);
	}
}