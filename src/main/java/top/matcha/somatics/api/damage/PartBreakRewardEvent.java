package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.parts.BreakBehavior;

public class PartBreakRewardEvent extends Event {
	private final ResolutionContext context;
	private final ResourceLocation partId;
	private final int stageIndex;
	private final @Nullable BreakBehavior behavior;
	private final boolean broken;
	private final boolean severed;
	private final List<ItemStack> generatedRewards;
	private final int limbEntityId;

	// 兼容旧构造的空载荷破坏报酬事件.
	public PartBreakRewardEvent(ResolutionContext context, ResourceLocation partId) {
		this(context, partId, -1, null, false, false, List.of(), -1);
	}

	// 构造携带阶段、奖励与残肢信息的不可取消通知事件.
	public PartBreakRewardEvent(ResolutionContext context, ResourceLocation partId, int stageIndex,
			@Nullable BreakBehavior behavior, boolean broken, boolean severed,
			List<ItemStack> generatedRewards, int limbEntityId) {
		this.context = Objects.requireNonNull(context, "context");
		this.partId = Objects.requireNonNull(partId, "partId");
		this.stageIndex = stageIndex;
		this.behavior = behavior;
		this.broken = broken;
		this.severed = severed;
		Objects.requireNonNull(generatedRewards, "generatedRewards");
		List<ItemStack> rewardCopy = new ArrayList<>(generatedRewards.size());
		for (ItemStack stack : generatedRewards) {
			rewardCopy.add(Objects.requireNonNull(stack, "generated reward").copy());
		}
		this.generatedRewards = List.copyOf(rewardCopy);
		this.limbEntityId = limbEntityId;
	}

	// 返回本次命中上下文.
	public ResolutionContext getContext() {
		return context;
	}

	// 返回发生破坏的逻辑部位 id.
	public ResourceLocation getPartId() {
		return partId;
	}

	// 返回被破坏阶段的索引.
	public int getStageIndex() {
		return stageIndex;
	}

	// 返回被破坏阶段的行为类型.
	public @Nullable BreakBehavior getBehavior() {
		return behavior;
	}

	// 判断部位是否已完全破坏.
	public boolean isBroken() {
		return broken;
	}

	// 判断本次破坏是否导致部位切断.
	public boolean isSevered() {
		return severed;
	}

	// 返回本次实际生成的奖励物品副本.
	public List<ItemStack> getGeneratedRewards() {
		return generatedRewards;
	}

	// 返回生成的残肢实体网络 id，未生成时为 -1.
	public int getLimbEntityId() {
		return limbEntityId;
	}
}