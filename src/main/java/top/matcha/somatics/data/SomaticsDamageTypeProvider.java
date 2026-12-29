package top.matcha.somatics.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageType;
import net.minecraftforge.common.data.DatapackBuiltinEntriesProvider;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.common.damage.SomaticsDamageTypes;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

public class SomaticsDamageTypeProvider extends DatapackBuiltinEntriesProvider {
	private static final String SETTLED_DAMAGE_MESSAGE_ID = SomaticsCore.MODID + ".settled_damage";

	public SomaticsDamageTypeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider) {
		super(output, lookupProvider, new RegistrySetBuilder().add(Registries.DAMAGE_TYPE, (context) -> {
			context.register(
					SomaticsDamageTypes.SETTLED_DAMAGE,
					new DamageType(
							SETTLED_DAMAGE_MESSAGE_ID,
							DamageScaling.NEVER,
							0.0F
					)
			);
		}), Set.of(SomaticsCore.MODID));
	}
}