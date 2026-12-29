package top.matcha.somatics.api.damage;

@FunctionalInterface
public interface ResolutionHandler {

	// 处理单个管线阶段.
	void handle(ResolutionContext context);
}