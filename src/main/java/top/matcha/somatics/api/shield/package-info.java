/**
 * 怪物护盾 API（2026-12-28 重构定稿）.
 *
 * <p>两类护盾：{@link top.matcha.somatics.api.shield.ShieldType#IMMUNITY} 免伤屏障（匹配即整击无效,
 * 无伤害/冲击/异常积蓄；投射物命中时给出 {@link top.matcha.somatics.api.shield.ProjectileDisposition} 处置,
 * 即原“弹开箭矢”并入此类）；{@link top.matcha.somatics.api.shield.ShieldType#DURABILITY} 耐久护盾部位
 * （额外生成的独立受击部位, 有碰撞箱与耐久池, 命中只扣护盾耐久, 不扣本体血量, 耐久归零即打碎移除）.</p>
 *
 * <p>一个怪物同时最多只有一层护盾, 转状态或被打碎即移除. 具体怪物护盾数值, 状态与表现由使用方注册.
 * 当前实现包含数据模型, 内存账本, 纯判定/耐久计算与运行期到期清理；网络同步, 持久化, 实体级碰撞与
 * 投射物 kill/drop 的实际执行随后续管线/运行期步骤接入.</p>
 */
package top.matcha.somatics.api.shield;