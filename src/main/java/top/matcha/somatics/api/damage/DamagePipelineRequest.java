package top.matcha.somatics.api.damage;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ShieldState;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class DamagePipelineRequest {
	private final DamagePacket packet;
	private final UUID targetId;
	private final DamageCalculationInput targetInput;
	private final @Nullable ResourceLocation hitPartId;
	private final int boxIndex;
	private final Set<ResourceLocation> partTags;
	private final int partStageBefore;
	private final boolean partBrokenBefore;
	private final boolean partSeveredBefore;
	private final @Nullable ShieldState shield;
	private final boolean shieldTarget;
	private final boolean preview;

	// 纯 Java 受击管线请求：不持有实体或世界引用, 由 DamageResolver…
	public DamagePipelineRequest(DamagePacket packet, UUID targetId, DamageCalculationInput targetInput, @Nullable ResourceLocation hitPartId, int boxIndex, Set<ResourceLocation> partTags, int partStageBefore, boolean partBrokenBefore, boolean partSeveredBefore, @Nullable ShieldState shield, boolean shieldTarget, boolean preview) {
		Objects.requireNonNull(packet, "packet");
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(targetInput, "targetInput");
		Objects.requireNonNull(partTags, "partTags");
		Set<ResourceLocation> tagCopy = new LinkedHashSet<>();
		for (ResourceLocation tag : partTags) {
			tagCopy.add(Objects.requireNonNull(tag, "part tag"));
		}
		partTags = Collections.unmodifiableSet(tagCopy);
		if (shieldTarget) {
			if (!(shield instanceof DurabilityShieldState)) {
				throw new IllegalArgumentException("shieldTarget request requires a DurabilityShieldState");
			}
			DurabilityShieldState durability = (DurabilityShieldState) shield;
			if (hitPartId != null) {
				throw new IllegalArgumentException("Durability shield hit must not specify a body part id");
			}
			if (boxIndex < 0 || boxIndex >= durability.spec().boxCount()) {
				throw new IllegalArgumentException("Shield boxIndex " + boxIndex + " out of range 0.."
						+ (durability.spec().boxCount() - 1));
			}
			partTags = Set.of();
			partStageBefore = -1;
			partBrokenBefore = false;
			partSeveredBefore = false;
		} else if (hitPartId == null) {
			if (boxIndex != -1) {
				throw new IllegalArgumentException("Body hit without part id must use boxIndex=-1, got " + boxIndex);
			}
			if (partStageBefore != -1 || partBrokenBefore || partSeveredBefore) {
				throw new IllegalArgumentException("Body hit without part id must not carry part stage state");
			}
			partTags = Set.of();
		} else {
			if (boxIndex < 0) {
				throw new IllegalArgumentException("Body part hit requires boxIndex >= 0, got " + boxIndex);
			}
			if (partStageBefore < 0) {
				throw new IllegalArgumentException("Body part hit requires partStageBefore >= 0, got " + partStageBefore);
			}
		}

		this.packet = packet;
		this.targetId = targetId;
		this.targetInput = targetInput;
		this.hitPartId = hitPartId;
		this.boxIndex = boxIndex;
		this.partTags = partTags;
		this.partStageBefore = partStageBefore;
		this.partBrokenBefore = partBrokenBefore;
		this.partSeveredBefore = partSeveredBefore;
		this.shield = shield;
		this.shieldTarget = shieldTarget;
		this.preview = preview;
	}

	// 构造无部位, 无护盾的本体命中请求.
	public static DamagePipelineRequest body(DamagePacket packet, UUID targetId, DamageCalculationInput targetInput) {
		return new DamagePipelineRequest(packet, targetId, targetInput, null, -1, Set.of(), -1, false, false,
				null, false, false);
	}

	// 构造带当前护盾快照的无部位本体命中请求.
	public static DamagePipelineRequest bodyWithShield(DamagePacket packet, UUID targetId,
													   DamageCalculationInput targetInput,
													   @Nullable ShieldState shield) {
		return new DamagePipelineRequest(packet, targetId, targetInput, null, -1, Set.of(), -1, false, false,
				shield, false, false);
	}

	// 构造命中本体部位的请求（阶段从 0 开始, 未破坏未失活, 无护盾）.
	public static DamagePipelineRequest bodyPart(DamagePacket packet, UUID targetId,
												 DamageCalculationInput targetInput,
												 ResourceLocation hitPartId, int boxIndex, Set<ResourceLocation> partTags) {
		return new DamagePipelineRequest(packet, targetId, targetInput, hitPartId, boxIndex, partTags, 0,
				false, false, null, false, false);
	}

	// 构造耐久护盾命中请求.
	public static DamagePipelineRequest shieldHit(DamagePacket packet, UUID targetId,
												  DamageCalculationInput hostInput,
												  DurabilityShieldState shield, int shieldBoxIndex) {
		return new DamagePipelineRequest(packet, targetId, hostInput, null, shieldBoxIndex, Set.of(), -1, false,
				false, shield, true, false);
	}

	// 返回替换护盾快照后的请求副本.
	public DamagePipelineRequest withShield(@Nullable ShieldState newShield) {
		return new DamagePipelineRequest(packet, targetId, targetInput, hitPartId, boxIndex, partTags, partStageBefore,
				partBrokenBefore, partSeveredBefore, newShield, shieldTarget, preview);
	}

	// 返回预览请求副本（preview=true）.
	public DamagePipelineRequest asPreview() {
		if (preview) {
			return this;
		}
		return new DamagePipelineRequest(packet, targetId, targetInput, hitPartId, boxIndex, partTags, partStageBefore,
				partBrokenBefore, partSeveredBefore, shield, shieldTarget, true);
	}
}