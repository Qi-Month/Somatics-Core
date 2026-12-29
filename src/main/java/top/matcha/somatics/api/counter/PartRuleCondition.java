package top.matcha.somatics.api.counter;

@FunctionalInterface
public interface PartRuleCondition {
	// 在每次积累时实时判断该部位规则是否放行.
	boolean test(PartRuleContext context);
}