package top.matcha.somatics.common.network;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.damage.AuthoritativeHitFeedbackEvent;
import top.matcha.somatics.api.damage.AuthoritativeHitResult;
import top.matcha.somatics.api.damage.HitReceipt;
import top.matcha.somatics.api.damage.ImpactLevel;
import top.matcha.somatics.api.damage.ResolutionOutcome;

public class AuthoritativeHitFeedbackPacket {
	private final int requestId;
	private final int targetEntityId;
	private final boolean hit;
	private final boolean shieldHit;
	private final @Nullable ResourceLocation partId;
	private final @Nullable ResourceLocation shieldSourceId;
	private final int boxIndex;
	private final @Nullable ResolutionOutcome outcome;
	private final float finalDamage;
	private final float totalHealthDamage;
	private final int stageAfter;
	private final boolean broken;
	private final boolean severed;
	private final boolean deflected;
	private final boolean shieldInvalidated;
	private final boolean shieldBroken;
	private final @Nullable ImpactLevel staggerLevel;

	// 构造服务端权威命中反馈网络包.
	public AuthoritativeHitFeedbackPacket(int requestId, int targetEntityId, boolean hit, boolean shieldHit,
			@Nullable ResourceLocation partId, @Nullable ResourceLocation shieldSourceId, int boxIndex,
			@Nullable ResolutionOutcome outcome, float finalDamage, float totalHealthDamage, int stageAfter,
			boolean broken, boolean severed, boolean deflected, boolean shieldInvalidated, boolean shieldBroken,
			@Nullable ImpactLevel staggerLevel) {
		this.requestId = requestId;
		this.targetEntityId = targetEntityId;
		this.hit = hit;
		this.shieldHit = shieldHit;
		this.partId = partId;
		this.shieldSourceId = shieldSourceId;
		this.boxIndex = boxIndex;
		this.outcome = outcome;
		this.finalDamage = finalDamage;
		this.totalHealthDamage = totalHealthDamage;
		this.stageAfter = stageAfter;
		this.broken = broken;
		this.severed = severed;
		this.deflected = deflected;
		this.shieldInvalidated = shieldInvalidated;
		this.shieldBroken = shieldBroken;
		this.staggerLevel = staggerLevel;
	}

	// 从服务端权威命中结果构造反馈网络包.
	public static AuthoritativeHitFeedbackPacket fromResult(int requestId, int targetEntityId,
			AuthoritativeHitResult result) {
		HitReceipt receipt = result.receipt();
		if (receipt == null) {
			return new AuthoritativeHitFeedbackPacket(requestId, targetEntityId, false, false, null, null, -1,
					null, 0.0F, 0.0F, -1, false, false, false, false, false, null);
		}
		return new AuthoritativeHitFeedbackPacket(requestId, targetEntityId, true, result.shieldHit(),
				result.partId(), result.shieldSourceId(), result.boxIndex(), receipt.outcome(), receipt.finalDamage(),
				receipt.totalHealthDamage(), receipt.stageAfter(), receipt.broken(), receipt.severed(),
				receipt.deflected(), receipt.shieldInvalidated(), receipt.shieldBroken(), receipt.staggerLevel());
	}

	// 返回请求关联 id.
	public int requestId() {
		return requestId;
	}

	// 将反馈字段写入网络缓冲区.
	public void encode(FriendlyByteBuf buffer) {
		buffer.writeVarInt(requestId);
		buffer.writeVarInt(targetEntityId);
		buffer.writeBoolean(hit);
		buffer.writeBoolean(shieldHit);
		writeNullableId(buffer, partId);
		writeNullableId(buffer, shieldSourceId);
		buffer.writeVarInt(boxIndex);
		buffer.writeBoolean(outcome != null);
		if (outcome != null) {
			buffer.writeVarInt(outcome.ordinal());
		}
		buffer.writeFloat(finalDamage);
		buffer.writeFloat(totalHealthDamage);
		buffer.writeVarInt(stageAfter);
		buffer.writeBoolean(broken);
		buffer.writeBoolean(severed);
		buffer.writeBoolean(deflected);
		buffer.writeBoolean(shieldInvalidated);
		buffer.writeBoolean(shieldBroken);
		buffer.writeVarInt(staggerLevel == null ? -1 : staggerLevel.ordinal());
	}

	// 从网络缓冲区解码服务端权威命中反馈.
	public static AuthoritativeHitFeedbackPacket decode(FriendlyByteBuf buffer) {
		int requestId = buffer.readVarInt();
		int targetEntityId = buffer.readVarInt();
		boolean hit = buffer.readBoolean();
		boolean shieldHit = buffer.readBoolean();
		ResourceLocation partId = readNullableId(buffer);
		ResourceLocation shieldSourceId = readNullableId(buffer);
		int boxIndex = buffer.readVarInt();
		ResolutionOutcome outcome = buffer.readBoolean() ? outcomeByOrdinal(buffer.readVarInt()) : null;
		float finalDamage = buffer.readFloat();
		float totalHealthDamage = buffer.readFloat();
		int stageAfter = buffer.readVarInt();
		boolean broken = buffer.readBoolean();
		boolean severed = buffer.readBoolean();
		boolean deflected = buffer.readBoolean();
		boolean shieldInvalidated = buffer.readBoolean();
		boolean shieldBroken = buffer.readBoolean();
		int staggerOrdinal = buffer.readVarInt();
		ImpactLevel staggerLevel = staggerOrdinal < 0 ? null : impactLevelByOrdinal(staggerOrdinal);
		return new AuthoritativeHitFeedbackPacket(requestId, targetEntityId, hit, shieldHit, partId,
				shieldSourceId, boxIndex, outcome, finalDamage, totalHealthDamage, stageAfter, broken, severed,
				deflected, shieldInvalidated, shieldBroken, staggerLevel);
	}

	// 在主线程向客户端事件总线发布权威命中反馈.
	public static void handle(AuthoritativeHitFeedbackPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
		NetworkEvent.Context context = contextSupplier.get();
		context.setPacketHandled(true);
		context.enqueueWork(() -> {
			DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> {
				return () -> {
					MinecraftForge.EVENT_BUS.post(new AuthoritativeHitFeedbackEvent(packet.requestId,
							packet.targetEntityId, packet.hit, packet.shieldHit, packet.partId, packet.shieldSourceId,
							packet.boxIndex, packet.outcome, packet.finalDamage, packet.totalHealthDamage,
							packet.stageAfter, packet.broken, packet.severed, packet.deflected,
							packet.shieldInvalidated, packet.shieldBroken, packet.staggerLevel));
				};
			});
		});
	}

	// 写入可空的资源位置字段.
	private static void writeNullableId(FriendlyByteBuf buffer, @Nullable ResourceLocation id) {
		buffer.writeBoolean(id != null);
		if (id != null) {
			buffer.writeResourceLocation(id);
		}
	}

	// 读取可空的资源位置字段.
	private static @Nullable ResourceLocation readNullableId(FriendlyByteBuf buffer) {
		return buffer.readBoolean() ? buffer.readResourceLocation() : null;
	}

	// 按下标还原结算结果枚举，越界时返回空.
	private static @Nullable ResolutionOutcome outcomeByOrdinal(int ordinal) {
		ResolutionOutcome[] values = ResolutionOutcome.values();
		if (ordinal < 0 || ordinal >= values.length) {
			return null;
		}
		return values[ordinal];
	}

	// 按下标还原硬直等级枚举，越界时返回空.
	private static @Nullable ImpactLevel impactLevelByOrdinal(int ordinal) {
		ImpactLevel[] values = ImpactLevel.values();
		if (ordinal < 0 || ordinal >= values.length) {
			return null;
		}
		return values[ordinal];
	}
}