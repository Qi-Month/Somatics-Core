package top.matcha.somatics.test;

import top.matcha.somatics.test.dragon.EnderDragonTestParts;

public class SomaticsTestContent {
	private static boolean registered;

	// 禁止实例化测试内容入口
	private SomaticsTestContent() {
	}

		// 在模组构造阶段登记全部测试内容
		public static synchronized void register() {
		if (registered) {
			return;
		}
		registered = true;
		EnderDragonTestParts.register();
	}
}