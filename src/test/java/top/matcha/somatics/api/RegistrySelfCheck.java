package top.matcha.somatics.api;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import top.matcha.somatics.api.parts.BodyPartChecks;
import top.matcha.somatics.api.playerstate.PlayerStateValueChecks;
import top.matcha.somatics.common.parts.PartStateChecks;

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
        int partChecks = BodyPartChecks.run();
        int playerChecks = PlayerStateValueChecks.run();
        int stateChecks = PartStateChecks.run();
        System.out.println("[registry-check] body parts: " + partChecks + " checks passed");
        System.out.println("[registry-check] player state values: " + playerChecks + " checks passed");
        System.out.println("[registry-check] part runtime state: " + stateChecks + " checks passed");
        System.out.println("[registry-check] OK, total " + (partChecks + playerChecks + stateChecks) + " checks passed");
    }
}
