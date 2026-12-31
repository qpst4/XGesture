# UI 页面复核清单

每次新增或重做页面时逐项确认；没有真机截图和保存后列表结果，不得标记完成。

## 1. 页面结构映射

先写出：

```text
页面区域 → 组件 → 理由
```

- [ ] 跳转型行使用 `SettingNavigationRow`
- [ ] 跳转型行有 title、subtitle
- [ ] 跳转型行有标准 Miuix 箭头
- [ ] 行内控制型行使用 `BasicComponent + miuixGroupedCardItem`
- [ ] `BasicComponent` 的 summary 不为空
- [ ] 空状态在 `groupedCardItems` 或完整宽度卡片内
- [ ] 没有裸 `Card(`
- [ ] 没有手写 `Row + Text` 冒充设置行

## 2. 卡片与边距

- [ ] 页面左右边距统一 12dp
- [ ] 卡片组之间 12dp
- [ ] 行内边距使用 `BasicComponentDefaults.InsideMargin`
- [ ] 没有横向 0 的 `MiuixInsetCardComponentMargin`
- [ ] 弹窗/浮层内没有双重缩进
- [ ] 首段/尾段圆角由 `groupedCardItems` 处理
- [ ] 自带 `insideMargin` 的组件外面没有再包带横向边距的 `Card` / `GlassCard` / `Column`
- [ ] 弹窗内容区没有再手写 `padding(horizontal = 12.dp)`
- [ ] 卡片边界已用 `uiautomator` bounds 核对左右一致

## 3. 导航

- [ ] 页面跳转使用 `AppNavKey`
- [ ] 进入动画来自 Miuix NavHost
- [ ] 返回动画来自 Miuix NavHost
- [ ] 系统返回键逐层回退
- [ ] 没有用 `AnimatedContent` 冒充页面
- [ ] 没有用 `Dialog` / 全屏 `Surface` 冒充页面
- [ ] 选择器页面复用现有 `GestureActionPickerScreen`

## 4. 数据与保存

- [ ] 列表订阅 Store/Repository 可观察数据，或在 `ON_RESUME` / `LifecycleResumeEffect` 重新加载
- [ ] 没有仅靠本地 `remember(revision)` 刷新列表
- [ ] 保存调用真实 upsert/delete
- [ ] 保存后列表出现新项
- [ ] 保存后有明确反馈（列表/toast）
- [ ] 编辑已有项能回填名称和步骤

## 5. 真机验收

- [ ] 正常进入页面
- [ ] 正常返回页面
- [ ] 添加项
- [ ] 排序/删除
- [ ] 保存
- [ ] 返回列表看到新数据
- [ ] 重新进入编辑页数据仍在
- [ ] 截图留存

## 6. 静态检查

搜索本次改动文件：

- [ ] `summary = ""`
- [ ] 用于页面导航的 `AnimatedContent`；页内局部内容切换须就地标注 `// ui-patterns-ignore: local-transition`
- [ ] `Dialog`
- [ ] `Card(`
- [ ] `remember(revision)`
