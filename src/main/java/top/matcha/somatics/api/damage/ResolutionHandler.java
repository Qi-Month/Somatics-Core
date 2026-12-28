package top.matcha.somatics.api.damage;

/**
 * 受击管线阶段处理器.
 */
@FunctionalInterface
public interface ResolutionHandler {

    /**
     * 处理单个管线阶段.
     *
     * @param context 当前结算上下文（受阶段读写权限约束）
     */
    void handle(ResolutionContext context);
}