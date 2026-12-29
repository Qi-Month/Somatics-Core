package top.matcha.somatics.api.damage;

import net.minecraft.resources.ResourceLocation;

public class DamageResultFlags {

	public static final ResourceLocation SHIELDED = id("shielded");

	public static final ResourceLocation DEFLECTED = id("deflected");

	public static final ResourceLocation ZERO_DAMAGE = id("zero_damage");

	public static final ResourceLocation SHIELD_BROKEN = id("shield_broken");

	public static final ResourceLocation SHIELD_BYPASSED = id("shield_bypassed");

	public static final ResourceLocation DUPLICATE = id("duplicate");

	public static final ResourceLocation CANCELLED = id("cancelled");

	public static final ResourceLocation TARGET_UNAVAILABLE = id("target_unavailable");

	public static final ResourceLocation STAGGER_RESISTED = id("stagger_resisted");

	public static final ResourceLocation KNOCKBACK_ONLY = id("knockback_only");

	private DamageResultFlags() {
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("somatics_core", path);
	}
}