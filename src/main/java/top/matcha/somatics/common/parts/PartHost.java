package top.matcha.somatics.common.parts;

import org.jetbrains.annotations.Nullable;

/**
 * 由 LivingEntity mixin 实现的内部挂载接口: 每个被命中的 LivingEntity 实例持有自己的部位运行期附挂对象.
 *
 * <p>方法名带 {@code somatics$} 前缀以避免与其它模组的 mixin 冲突；不属于面向使用方的稳定 API.</p>
 */
public interface PartHost {

    @Nullable
    PartAttachment somatics$getAttachment();

    @Nullable
    PartAttachment somatics$getOrCreateAttachment();

    void somatics$onHostIdChanged(int hostId);
}
