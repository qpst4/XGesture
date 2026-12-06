package com.slideindex.app.overlay.panels

/**
 * 启动器空槽自动填充的候选过滤（角轮 / 圆环共用）。
 *
 * 只该作用在**候选收集**这一步：用户显式绑定到槽位上的应用不受影响——那是用户的明确选择。
 * 排除项包含：
 * - 自身包名（任何启动器都不该把自己自动填进空槽）；
 * - 用户配置的「自动填充黑名单」；
 * - 全局「隐藏应用」列表（隐藏了就不该被自动塞回轮盘）。
 */
fun isAutoFillExcluded(
    packageName: String,
    selfPackageName: String,
    excludedPackages: Set<String>,
    hiddenPackages: Set<String>,
): Boolean {
    if (packageName.isBlank()) return true
    if (packageName == selfPackageName) return true
    return packageName in excludedPackages || packageName in hiddenPackages
}
