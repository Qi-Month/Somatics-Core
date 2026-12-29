package top.matcha.somatics.api.damage;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import net.minecraft.network.FriendlyByteBuf;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.common.network.AuthoritativeHitFeedbackPacket;

public class AuthoritativeHitFeedbackChecks {

	private AuthoritativeHitFeedbackChecks() {
	}

	// 检查权威命中反馈包编码与解码往返.
	public static int run() {
		CheckSupport c = new CheckSupport();
		AuthoritativeHitFeedbackPacket miss = AuthoritativeHitFeedbackPacket.fromResult(12, 34,
				AuthoritativeHitResult.miss(34));
		c.equal(12, miss.requestId(), "miss feedback request id");
		AuthoritativeHitFeedbackPacket decodedMiss = roundTrip(miss);
		c.equal(12, decodedMiss.requestId(), "decoded miss feedback request id");
		c.equal(Arrays.toString(encode(miss)), Arrays.toString(encode(decodedMiss)), "miss feedback round trip");
		AuthoritativeHitFeedbackPacket hit = new AuthoritativeHitFeedbackPacket(7, 99, true, true,
				net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("somatics_core", "head"),
				net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("somatics_core", "shield"),
				2, ResolutionOutcome.SETTLED, 12.5F, 4.0F, 1, true, false, false, false, false,
				ImpactLevel.STAGGER);
		AuthoritativeHitFeedbackPacket decodedHit = roundTrip(hit);
		c.equal(7, decodedHit.requestId(), "decoded hit feedback request id");
		c.equal(Arrays.toString(encode(hit)), Arrays.toString(encode(decodedHit)), "hit feedback round trip");
		return c.count();
	}

	// 将反馈包经缓冲区编码后解码并保留字节数组.
	private static AuthoritativeHitFeedbackPacket roundTrip(AuthoritativeHitFeedbackPacket packet) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		packet.encode(buffer);
		return AuthoritativeHitFeedbackPacket.decode(buffer);
	}

	// 编码反馈包并返回可比较的字节数组.
	private static byte[] encode(AuthoritativeHitFeedbackPacket packet) {
		ByteBuf buffer = Unpooled.buffer();
		FriendlyByteBuf friendly = new FriendlyByteBuf(buffer);
		packet.encode(friendly);
		byte[] bytes = new byte[buffer.readableBytes()];
		buffer.readBytes(bytes);
		return bytes;
	}
}