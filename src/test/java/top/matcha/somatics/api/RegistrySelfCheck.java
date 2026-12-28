package top.matcha.somatics.api;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import top.matcha.somatics.api.damage.DamageCalculatorChecks;
import top.matcha.somatics.api.damage.DamageChannelChecks;
import top.matcha.somatics.api.damage.DamageFastPathChecks;
import top.matcha.somatics.api.damage.DamagePipelineChecks;
import top.matcha.somatics.api.damage.VanillaDamageAdapterChecks;
import top.matcha.somatics.api.modifier.ModifierChecks;
import top.matcha.somatics.api.parts.BodyPartChecks;
import top.matcha.somatics.api.parts.HitzoneChecks;
import top.matcha.somatics.api.playerstate.PlayerStateValueChecks;
import top.matcha.somatics.api.shield.ShieldChecks;
import top.matcha.somatics.api.shield.ShieldDurabilityChecks;
import top.matcha.somatics.api.stagger.StaggerChecks;
import top.matcha.somatics.api.state.EntityStateChecks;
import top.matcha.somatics.common.modifier.ModifierStoreChecks;
import top.matcha.somatics.common.parts.PartStateChecks;
import top.matcha.somatics.common.shield.ShieldStoreChecks;
import top.matcha.somatics.common.stagger.StaggerStoreChecks;
import top.matcha.somatics.common.state.EntityStateStoreChecks;

/**
 * 注册层自检入口：运行 gradlew registryCheck 即可执行, 不需要启动游戏.
 */
public final class RegistrySelfCheck {

    private RegistrySelfCheck() {
    }

    public static void main(String[] args) {
        // 自检不启动游戏, 但 EntityType.Builder.build 需要原版注册表已完成引导, 因此执行原版 Bootstrap.
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (LinkageError e) {
            // Forge 47.4.20 在原版引导末尾追加 NetworkHooks.init(); 纯 JVM(非模组加载环境)下它会因事件总线初始化失败抛错.
            // 此时原版注册表已经完成引导, 自检继续; 若引导没有完成, 后面的 EntityType 构造会直接失败暴露问题.
            System.out.println("[registry-check] vanilla bootstrap completed before Forge network hook init failed: " + e);
        }
        int damageChecks = DamageChannelChecks.run();
        int hitzoneChecks = HitzoneChecks.run();
        int partChecks = BodyPartChecks.run();
        int playerChecks = PlayerStateValueChecks.run();
        int stateChecks = PartStateChecks.run();
        int modifierChecks = ModifierChecks.run();
        int modifierStoreChecks = ModifierStoreChecks.run();
        int calculatorChecks = DamageCalculatorChecks.run();
        int shieldChecks = ShieldChecks.run();
        int shieldDurabilityChecks = ShieldDurabilityChecks.run();
        int shieldStoreChecks = ShieldStoreChecks.run();
        int pipelineChecks = DamagePipelineChecks.run();
        int fastPathChecks = DamageFastPathChecks.run();
        int vanillaAdapterChecks = VanillaDamageAdapterChecks.run();
        int entityStateChecks = EntityStateChecks.run();
        int entityStateStoreChecks = EntityStateStoreChecks.run();
        int staggerChecks = StaggerChecks.run();
        int staggerStoreChecks = StaggerStoreChecks.run();
        System.out.println("[registry-check] damage channels: " + damageChecks + " checks passed");
        System.out.println("[registry-check] hitzones: " + hitzoneChecks + " checks passed");
        System.out.println("[registry-check] body parts: " + partChecks + " checks passed");
        System.out.println("[registry-check] player state values: " + playerChecks + " checks passed");
        System.out.println("[registry-check] part runtime state: " + stateChecks + " checks passed");
        System.out.println("[registry-check] modifiers: " + modifierChecks + " checks passed");
        System.out.println("[registry-check] modifier store: " + modifierStoreChecks + " checks passed");
        System.out.println("[registry-check] damage calculator: " + calculatorChecks + " checks passed");
        System.out.println("[registry-check] shields: " + shieldChecks + " checks passed");
        System.out.println("[registry-check] shield durability: " + shieldDurabilityChecks + " checks passed");
        System.out.println("[registry-check] shield store: " + shieldStoreChecks + " checks passed");
        System.out.println("[registry-check] damage pipeline: " + pipelineChecks + " checks passed");
        System.out.println("[registry-check] damage fast path: " + fastPathChecks + " checks passed");
        System.out.println("[registry-check] vanilla damage adapter: " + vanillaAdapterChecks + " checks passed");
        System.out.println("[registry-check] entity states: " + entityStateChecks + " checks passed");
        System.out.println("[registry-check] entity state store: " + entityStateStoreChecks + " checks passed");
        System.out.println("[registry-check] stagger: " + staggerChecks + " checks passed");
        System.out.println("[registry-check] stagger store: " + staggerStoreChecks + " checks passed");
        System.out.println("[registry-check] OK, total "
                + (damageChecks + hitzoneChecks + partChecks + playerChecks + stateChecks
                + modifierChecks + modifierStoreChecks + calculatorChecks + shieldChecks
                + shieldDurabilityChecks + shieldStoreChecks + pipelineChecks + fastPathChecks + vanillaAdapterChecks
                + entityStateChecks + entityStateStoreChecks + staggerChecks + staggerStoreChecks)
                + " checks passed");
    }
}
