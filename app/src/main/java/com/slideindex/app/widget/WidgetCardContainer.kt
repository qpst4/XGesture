package com.slideindex.app.widget

import android.animation.ValueAnimator
import com.slideindex.app.widget.component.BuiltinComponentCatalog
import com.slideindex.app.widget.component.ClipboardCard
import com.slideindex.app.widget.component.HotNewsCard
import com.slideindex.app.widget.component.NOTIFICATION_CENTER_COMPONENT_TYPE
import com.slideindex.app.widget.component.NotificationCenterCard
import com.slideindex.app.widget.component.WIDGET_SCROLL_PROBE_TAG
import com.slideindex.app.widget.component.WidgetScrollProbe
import com.slideindex.app.widget.component.openHotNewsItem
import android.annotation.SuppressLint
import android.appwidget.AppWidgetHostView
import android.content.Context
import com.slideindex.app.R
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.isNotEmpty
import android.view.animation.DecelerateInterpolator
import com.slideindex.app.activity.findByIntentUri
import android.widget.FrameLayout
import android.graphics.Path
import androidx.core.view.isNotEmpty
import androidx.core.view.isVisible
import androidx.lifecycle.findViewTreeLifecycleOwner
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Card shell wrapping [ScalableFrameLayout] with delete / resize chrome.
 */
@SuppressLint("ViewConstructor") // Programmatically created widget card
class WidgetCardContainer(
  context: Context,
  initialItem: WidgetPanelItem,
  hostView: AppWidgetHostView?,
) : FrameLayout(context) {

  var item: WidgetPanelItem = initialItem
    private set
  var onDelete: (() -> Unit)? = null
  var onResize: ((spanX: Int, spanY: Int) -> Unit)? = null
  var onConfigure: (() -> Unit)? = null
  var onRestoreWidget: ((WidgetPanelItem) -> Unit)? = null
  var onEditItem: (() -> Unit)? = null
  var onStackManage: ((stackId: String) -> Unit)? = null
  var onCycleStack: (() -> Unit)? = null
  var onInteractionActiveChange: ((Boolean) -> Unit)? = null

  private val scalableFrame: ScalableFrameLayout
  private val loadingPlaceholder: WidgetLoadingPlaceholder
  private val deleteButton: View
  private val resizeHandle: ResizeHandleView
  private val configureButton: View
  private val editPencilButton: View
  private val editPencilDrawable by lazy {
    androidx.core.content.ContextCompat.getDrawable(context, com.slideindex.app.R.drawable.ic_iconoir_edit_pencil)
      ?.mutate()
      ?.apply { setTint(Color.WHITE) }
  }
  private val stackManageButton: View
  private val stackIndexButton: android.widget.TextView
  private var stackCount: Int = 1
  private var stackActiveIndex: Int = 0
  private var stackTargetHighlighted: Boolean = false
  private var editModeEnabled = false
  private var previewSpanX = item.spanX
  private var previewSpanY = item.spanY
  private var previewWidthPx = 0
  private var previewHeightPx = 0
  private var previewingResize = false
  private var resizeSnapAnimator: ValueAnimator? = null
  private var hostEverBound = false
  private var pendingHostLayoutCommit: Runnable? = null
  private var lastDebouncedCommitSpanX = -1
  private var lastDebouncedCommitSpanY = -1
  /** 应用/快捷方式/动作格子里的「图标 + 名称」两层视图；小组件卡为 null。 */
  private var appContentView: android.widget.LinearLayout? = null
  private var appIconView: androidx.appcompat.widget.AppCompatImageView? = null
  private var appLabelView: android.widget.TextView? = null
  /** 是否显示名称（由 [WidgetCanvasLayout.appLabelsVisible] 下发）。 */
  private var showAppLabels: Boolean = true
  /** 内置 Compose 组件宿主（非系统 AppWidget 时替代 [scalableFrame]）。 */
  private var componentComposeView: View? = null
  /** 面板窗口的 Compose 生命周期宿主；挂上 ViewTree 后缓存，不在面板里时为 null。 */
  private var panelComposeOwner: com.slideindex.app.overlay.OverlayComposeOwner? = null

  private val density = resources.displayMetrics.density
  private val cardCornerRadiusPx = 16f * density
  private val editFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0x1AFFFFFF // 白色 10% 底色
    style = Paint.Style.FILL
  }
  private val editOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0x40FFFFFF // 白色 25% 描边
    style = Paint.Style.STROKE
    strokeWidth = 1f * density
  }
  private val stackHighlightFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0x3DFACC15 // 黄色强调底色 ~24%
    style = Paint.Style.FILL
  }
  private val stackHighlightStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0xFFFACC15.toInt() // 黄色 2dp 边框
    style = Paint.Style.STROKE
    strokeWidth = 2f * density
  }
  private val stackActiveDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0xC7FFFFFF.toInt() // 白色 78%
    style = Paint.Style.FILL
  }
  private val stackInactiveDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = 0x4DFFFFFF // 白色 30%
    style = Paint.Style.FILL
  }

  init {
    clipChildren = false
    clipToPadding = false
    clipToOutline = false

    loadingPlaceholder = WidgetLoadingPlaceholder(context)
    scalableFrame = ScalableFrameLayout(context)

    if (item.itemType == ITEM_TYPE_APP || item.itemType == ITEM_TYPE_SHORTCUT || item.itemType == ITEM_TYPE_ACTION) {
      loadingPlaceholder.visibility = GONE
      scalableFrame.visibility = GONE
      val overrideClickAction = item.clickActionPayload
        .takeIf { it.isNotBlank() }
        ?.let { com.slideindex.app.launcher.QuickLauncherItemCodec.parseActionPayload(it) }
      val appView = android.widget.LinearLayout(context).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        val iconView = object : androidx.appcompat.widget.AppCompatImageView(context) {
          override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (item.cloneUserId > 0) {
              com.slideindex.app.util.CloneBadge.draw(
                canvas,
                width / 2f,
                height / 2f,
                minOf(width, height).toFloat(),
                circular = false,
              )
            }
          }
        }.apply {
          val icon = if (item.itemType == ITEM_TYPE_ACTION || overrideClickAction != null) {
            val action = overrideClickAction
              ?: com.slideindex.app.launcher.QuickLauncherItemCodec.parseActionPayload(item.intentUri)
              ?: item.intentUri.toIntOrNull()?.let { id ->
                runCatching {
                  com.slideindex.app.gesture.GestureAction.from(
                    com.slideindex.app.gesture.GestureActionType.fromId(id),
                    ""
                  )
                }.getOrNull()
              }
            val iconSizePx = (44 * density).roundToInt()
            if (action != null) {
              val appSettings = com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsSnapshot?.invoke(context)
                ?: com.slideindex.app.settings.AppSettings()
              val shape = appSettings.widgetPanelIconShape.resolve(appSettings.globalIconShape)
              if (action is com.slideindex.app.gesture.GestureAction.LaunchApp) {
                val appIcon = runCatching {
                  context.packageManager.getApplicationIcon(action.packageName)
                }.getOrNull()
                if (appIcon != null) {
                  val bitmap = appIcon.toBitmap(iconSizePx, iconSizePx)
                  val normalized = com.slideindex.app.overlay.layout.IconShapeNormalizer
                    .normalizeBitmap(bitmap, shape)
                  return@apply setImageDrawable(normalized.toDrawable(resources))
                }
              }
              // 「我的直达」/图片类直达的图标在应用内直达目录里：先按目录解析，
              // 否则会按启动 Intent 的包名（我们自己的预览 Activity）取成 XGesture 图标。
              if (action is com.slideindex.app.gesture.GestureAction.LaunchShortcut) {
                com.slideindex.app.activity.ManagedShortcutIconResolver
                  .drawableForLaunchShortcut(context, action, appSettings.activityShortcuts, "widget")
                  ?.let { drawable ->
                    val bitmap = drawable.toBitmap(iconSizePx, iconSizePx)
                    val normalized = com.slideindex.app.overlay.layout.IconShapeNormalizer
                      .normalizeBitmap(bitmap, shape)
                    return@apply setImageDrawable(normalized.toDrawable(resources))
                  }
              }
              val plateShape = when (shape) {
                com.slideindex.app.overlay.layout.FvIconShape.CIRCLE -> com.slideindex.app.util.GestureActionPlateShape.CIRCLE
                else -> com.slideindex.app.util.GestureActionPlateShape.ROUNDED_RECT
              }
              val rawBitmap = com.slideindex.app.util.GestureActionIconBitmap.get(
                action = action,
                sizePx = iconSizePx,
                tintArgb = Color.WHITE,
                outlined = true,
                withPlate = true,
                plateShape = plateShape,
                // 底板的轮廓要跟下面 normalizeBitmap 的裁剪形状一致，「雾」的亮边才不会被裁碎
                fvShape = shape,
            )
              val normalizedBitmap = com.slideindex.app.overlay.layout.IconShapeNormalizer.normalizeBitmap(rawBitmap, shape)
              normalizedBitmap.toDrawable(resources)
            } else null
          } else if (item.itemType == ITEM_TYPE_SHORTCUT) {
            val appSettingsEarly = com.slideindex.app.overlay.panels.PanelRuntimeHooks
              .settingsSnapshot?.invoke(context)
              ?: com.slideindex.app.settings.AppSettings()
            val rawHeldIntent = item.intentUri
            // 图片直达：intent 里带 extra_image_uri（可能被 URL 编码），按原图 URI 反查目录。
            val embeddedImageUri = if (rawHeldIntent.contains("extra_image_uri=")) {
              android.net.Uri.decode(
                rawHeldIntent.substringAfter("extra_image_uri=").substringBefore(';'),
              )
            } else null
            val imageMatched = embeddedImageUri?.let { targetUri ->
              appSettingsEarly.activityShortcuts.firstOrNull { sc ->
                com.slideindex.app.activity.ActivityShortcutImageSupport
                  .configFrom(sc)?.uri == targetUri
              }
            }
            if (imageMatched != null) {
              com.slideindex.app.activity.ManagedShortcutIconResolver
                .drawableForManaged(context, imageMatched)
                ?.let { drawable ->
                  val iconSizePx = (44 * density).roundToInt()
                  val shape = appSettingsEarly.widgetPanelIconShape
                    .resolve(appSettingsEarly.globalIconShape)
                  val bitmap = drawable.toBitmap(iconSizePx, iconSizePx)
                  val normalized = com.slideindex.app.overlay.layout.IconShapeNormalizer
                    .normalizeBitmap(bitmap, shape)
                  return@apply setImageDrawable(normalized.toDrawable(resources))
                }
            }
            // 宿主快捷方式在 intent 里带 `S.iconuri=...`：
            // package:<包名> / file:// / content:// 三种形态都要支持（值可能被 URL 编码）。
            val iconRef = Regex("iconuri=([^;]+)")
              .find(rawHeldIntent)
              ?.groupValues?.getOrNull(1)
              ?.let { android.net.Uri.decode(it) }
            if (!iconRef.isNullOrBlank()) {
              val shape = appSettingsEarly.widgetPanelIconShape
                .resolve(appSettingsEarly.globalIconShape)
              when {
                iconRef.startsWith("package:") -> {
                  val pkg = iconRef.removePrefix("package:")
                  if (pkg.isNotBlank()) {
                    val tagValue = pkg
                    tag = tagValue
                    WidgetAppIconCache.load(context, tagValue) { bitmap ->
                      if (tag == tagValue) {
                        val normalized = com.slideindex.app.overlay.layout.IconShapeNormalizer
                          .normalizeBitmap(bitmap, shape)
                        setImageDrawable(normalized.toDrawable(resources))
                      }
                    }
                    return@apply
                  }
                }
                iconRef.startsWith("content://") -> {
                  val bitmap = runCatching {
                    com.slideindex.app.util.ImageDecodeGuard.decodeUri(
                      context,
                      android.net.Uri.parse(iconRef),
                      maxSidePx = (44 * density).roundToInt(),
                    )
                  }.getOrNull()
                  if (bitmap != null) {
                    val normalized = com.slideindex.app.overlay.layout.IconShapeNormalizer
                      .normalizeBitmap(bitmap, shape)
                    return@apply setImageDrawable(normalized.toDrawable(resources))
                  }
                }
                iconRef.startsWith("file://") -> {
                  val path = android.net.Uri.parse(iconRef).path
                  val bitmap = path?.let { filePath ->
                    runCatching {
                      com.slideindex.app.util.ImageDecodeGuard.decodeFile(
                        filePath,
                        (44 * density).roundToInt(),
                      )
                    }.getOrNull()
                  }
                  if (bitmap != null) {
                    val normalized = com.slideindex.app.overlay.layout.IconShapeNormalizer
                      .normalizeBitmap(bitmap, shape)
                    return@apply setImageDrawable(normalized.toDrawable(resources))
                  }
                }
              }
            }

            // 「创建快捷方式」不在应用内直达目录里：先查按身份存的图标覆盖表。
            val overrideKey = item.intentUri.takeIf { it.isNotBlank() }?.let { "intent:$it" }
              ?: "{item.packageName}/{item.className}"
            com.slideindex.app.activity.ShortcutIconOverrideStore.iconPath(context, overrideKey)
              ?.let { path ->
                com.slideindex.app.activity.ShortcutIconStorage.loadBitmap(context, path)?.let { bitmap ->
                  val iconSizePx = (44 * density).roundToInt()
                  val shape = (com.slideindex.app.overlay.panels.PanelRuntimeHooks
                    .settingsSnapshot?.invoke(context)
                    ?: com.slideindex.app.settings.AppSettings())
                    .widgetPanelIconShape
                    .resolve((com.slideindex.app.overlay.panels.PanelRuntimeHooks
                      .settingsSnapshot?.invoke(context)
                      ?: com.slideindex.app.settings.AppSettings()).globalIconShape)
                  val normalized = com.slideindex.app.overlay.layout.IconShapeNormalizer
                    .normalizeBitmap(bitmap, shape)
                  return@apply setImageDrawable(normalized.toDrawable(resources))
                }
              }
            val appSettings = com.slideindex.app.overlay.panels.PanelRuntimeHooks
              .settingsSnapshot?.invoke(context)
              ?: com.slideindex.app.settings.AppSettings()
            val managed = appSettings.activityShortcuts
              .findByIntentUri(item.intentUri)
              ?: appSettings.activityShortcuts.firstOrNull {
                it.packageName == item.packageName &&
                  it.shortcutId == item.shortcutId &&
                  item.shortcutId.isNotBlank()
              }
              ?: appSettings.activityShortcuts.firstOrNull {
                it.packageName == item.packageName &&
                  item.className.isNotBlank() &&
                  it.activityClassName == item.className
              }
              ?: appSettings.activityShortcuts.firstOrNull {
                it.packageName == item.packageName &&
                  item.label.isNotBlank() &&
                  it.label == item.label
              }
            if (managed != null) {
              com.slideindex.app.activity.ManagedShortcutIconResolver
                .drawableForManaged(context, managed)
                ?.let { drawable ->
                  val iconSizePx = (44 * density).roundToInt()
                  val shape = appSettings.widgetPanelIconShape.resolve(appSettings.globalIconShape)
                  val bitmap = drawable.toBitmap(iconSizePx, iconSizePx)
                  val normalized = com.slideindex.app.overlay.layout.IconShapeNormalizer
                    .normalizeBitmap(bitmap, shape)
                  return@apply setImageDrawable(normalized.toDrawable(resources))
                }
            }
            if (item.shortcutId.isEmpty()) {
              null
            } else runCatching {
              val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? android.content.pm.LauncherApps
              val query = android.content.pm.LauncherApps.ShortcutQuery().apply {
                setPackage(item.packageName)
                val intentQueryId = runCatching {
                  android.content.Intent
                    .parseUri(item.intentUri, android.content.Intent.URI_INTENT_SCHEME)
                    .data?.getQueryParameter("id")
                }.getOrNull()
                setShortcutIds(listOf(intentQueryId ?: item.shortcutId))
                setQueryFlags(
                  android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                  android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                  android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                )
              }
              val info = launcherApps?.getShortcuts(query, android.os.Process.myUserHandle())?.firstOrNull()
              if (info != null) {
                launcherApps.getShortcutIconDrawable(info, resources.displayMetrics.densityDpi)
              } else null
            }.getOrNull()
          } else null
          setImageDrawable(icon)
          // 应用图标不在构造期同步取：PackageManager 在部分 OEM（Flyme）上会走主题引擎逐像素重绘，
          // 主线程同步调用会让面板首帧卡住数百毫秒。这里统一走缓存 + 后台线程。
          if (icon == null && item.packageName.isNotEmpty()) {
            val iconPackage = item.packageName
            tag = iconPackage
            WidgetAppIconCache.load(context, iconPackage) { bitmap ->
              if (tag == iconPackage) {
                val appSettings = com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsSnapshot?.invoke(context)
                  ?: com.slideindex.app.settings.AppSettings()
                val shape = appSettings.widgetPanelIconShape.resolve(appSettings.globalIconShape)
                val normalizedBitmap = com.slideindex.app.overlay.layout.IconShapeNormalizer.normalizeBitmap(bitmap, shape)
                setImageDrawable(normalizedBitmap.toDrawable(resources))
              }
            }
          }
        }
        val iconSize = (44 * density).roundToInt()
        addView(iconView, LayoutParams(iconSize, iconSize))

        val isDark = com.slideindex.app.overlay.OverlayPanelTheme.isDarkTheme(context)
        // 动作卡片的名称：组合动作的条目里只存 presetId，标签必须按 id 现查组合库。
        // 旧数据里存的是「组合动作」这种类型名，光靠 item.label 会一直是错的（也跟不上改名）。
        val actionForLabel = overrideClickAction ?: if (item.itemType == ITEM_TYPE_ACTION) {
          com.slideindex.app.launcher.QuickLauncherItemCodec.parseActionPayload(item.intentUri)
        } else {
          null
        }
        val labelText: CharSequence = when {
          overrideClickAction != null ->
            com.slideindex.app.ui.gesturepicker.gestureActionLabelText(context, overrideClickAction)
          actionForLabel is com.slideindex.app.gesture.GestureAction.CompositeRef ->
            com.slideindex.app.ui.gesturepicker.gestureActionLabelText(context, actionForLabel)
          else -> item.label.ifBlank {
            if (actionForLabel != null) {
              com.slideindex.app.ui.gesturepicker.gestureActionLabelText(context, actionForLabel)
            } else ""
          }
        }
        val labelView = android.widget.TextView(context).apply {
          text = labelText
          setTextColor(if (isDark) 0xFFEDEDED.toInt() else 0xFF1F1F1F.toInt())
          setShadowLayer(
            2f * density,
            0f,
            1f * density,
            if (isDark) 0x99000000.toInt() else 0x33FFFFFF.toInt()
          )
          includeFontPadding = false
          setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 8f)
          gravity = Gravity.CENTER
          maxLines = 1
          ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val labelParams = LayoutParams(
          LayoutParams.WRAP_CONTENT,
          LayoutParams.WRAP_CONTENT,
        ).apply {
          topMargin = (4 * density).roundToInt()
        }
        addView(labelView, labelParams)
        appContentView = this
        appIconView = iconView
        appLabelView = labelView
      }
      addView(appView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
        gravity = Gravity.CENTER
      })
      appView.setOnLongClickListener {
        val embedded = (parent as? WidgetCanvasLayout)?.embeddedInteractive == true
        if (embedded && !editModeEnabled && item.longPressActionPayload.isNotBlank()) {
          performLongPressAction()
        } else {
          false
        }
      }
      appView.setOnClickListener {
        if (!editModeEnabled) {
          if (item.clickActionPayload.isNotBlank() &&
            executeConfiguredAction(item.clickActionPayload, item.clickLaunchMode)
          ) {
            return@setOnClickListener
          }
          if (item.itemType == ITEM_TYPE_ACTION) {
            val action = com.slideindex.app.launcher.QuickLauncherItemCodec.parseActionPayload(item.intentUri)
            if (action != null) {
              com.slideindex.app.overlay.WidgetPopupOverlayWindow.dismiss()
              val runner = com.slideindex.app.overlay.panels.PanelRuntimeHooks.gestureActionRunner
              if (runner != null) {
                val settings = com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsSnapshot?.invoke(context)
                  ?: com.slideindex.app.settings.AppSettings()
                runner.run(
                  action = action,
                  settings = settings,
                  longPressArmed = false,
                  anchorRawX = null,
                  anchorRawY = null,
                  panelSide = null,
                )
              } else {
                com.slideindex.app.service.SlideIndexAccessibilityService.perform(action)
              }
            }
          } else if (item.itemType == ITEM_TYPE_SHORTCUT) {
            com.slideindex.app.overlay.WidgetPopupOverlayWindow.dismiss()
            val launched = runCatching {
              val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? android.content.pm.LauncherApps
              launcherApps?.startShortcut(item.packageName, item.shortcutId, null, null, android.os.Process.myUserHandle())
              true
            }.getOrDefault(false)
            if (!launched && item.intentUri.isNotEmpty()) {
              runCatching {
                val intent = android.content.Intent.parseUri(item.intentUri, 0).apply {
                  addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
              }
            }
          } else if (item.packageName.isNotEmpty()) {
            com.slideindex.app.overlay.WidgetPopupOverlayWindow.dismiss()
            if (item.clickLaunchMode == WidgetPanelItem.LAUNCH_MODE_FREEFORM && item.cloneUserId <= 0) {
              val settings = com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsSnapshot?.invoke(context)
                ?: com.slideindex.app.settings.AppSettings()
              com.slideindex.app.util.FreeWindowLauncher.launchPackageInFreeWindow(
                context = context,
                packageName = item.packageName,
                settings = settings,
              )
            } else if (item.cloneUserId > 0) {
              // 应用分身：那是另一个 user 下的实例，必须跨 user 启动
              // （有特权走 shell，没有特权走透明跳板），不能按主实例的 launch intent 起。
              runCatching {
                com.slideindex.app.util.CloneAppLauncher.launch(
                  context,
                  item.packageName,
                  item.cloneUserId,
                )
              }
            } else {
              // 主实例也走与分身同一条链（shell / 前台跳板）；没走通再退回 launchIntent。
              com.slideindex.app.util.CloneAppLauncher.launchMainAsync(context, item.packageName) {
                runCatching {
                  val pm = context.packageManager
                  val launchIntent = pm.getLaunchIntentForPackage(item.packageName)
                    ?: android.content.Intent().apply {
                      component = android.content.ComponentName(item.packageName, item.className)
                      addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                  context.startActivity(launchIntent)
                }
              }
            }
          }
        }
      }
    } else if (hostView != null) {
      scalableFrame.bindWidget(hostView, item.appWidgetId, item.spanX, item.spanY)
      loadingPlaceholder.visibility = GONE
      hostEverBound = true
    } else if (item.itemType == ITEM_TYPE_WIDGET) {
      // 单进程后宿主视图与编辑器同进程：调用方没传视图时自己取一次，
      // 否则编辑器永远停在占位卡（以前只有 :overlay 进程能创建宿主视图）。
      val selfHostView = runCatching {
        WidgetPopupHost.startListening(context)
        WidgetPopupHost.obtainHostView(context, item.appWidgetId)
      }.getOrNull()
      if (selfHostView != null && item.itemType == ITEM_TYPE_WIDGET) {
        scalableFrame.visibility = VISIBLE
        scalableFrame.bindWidget(selfHostView, item.appWidgetId, item.spanX, item.spanY)
        loadingPlaceholder.visibility = GONE
        hostEverBound = true
        updateScalableTargetFromContainer()
        scalableFrame.commitHostLayout()
      } else {
        loadingPlaceholder.visibility = VISIBLE
        if (item.packageName.isNotBlank() && item.className.isNotBlank()) {
          loadingPlaceholder.showRestorePrompt(item.label) {
            if (!editModeEnabled) {
              onRestoreWidget?.invoke(this.item)
            }
          }
        }
      }
    }

    addView(loadingPlaceholder, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    addView(scalableFrame, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

    // 内置组件卡片（Compose 自绘，非系统 AppWidget）：加载占位与缩放容器都隐藏，
    // 直接挂一个 ComposeView；宿主卡片容器只负责尺寸与裁剪。
    // 注意：生命周期宿主挂在面板窗口根视图（WidgetPopupOverlayWindow）上，
    // 这里不要再自建 owner，否则 Compose 在 attach 时找不到 recomposer。
    if (item.itemType == ITEM_TYPE_COMPONENT) {
      loadingPlaceholder.visibility = GONE
      scalableFrame.visibility = GONE
      val composeView = androidx.compose.ui.platform.ComposeView(context)
      componentComposeView = composeView
      composeView.setContent {
        // 面板里可能有多种内置组件，按落盘的 componentType 分派；
        // 未知/旧数据仍按热点资讯渲染（与分派前行为一致）。
        when (item.componentType) {
          NOTIFICATION_CENTER_COMPONENT_TYPE -> NotificationCenterCard(
            componentType = item.componentType,
            // 长按标题弹出独立浮窗；回调同样由容器延后一拍（见 postComponentCallback 的说明）。
            onOpenFloat = {
              postComponentCallback {
                com.slideindex.app.widget.component.NotificationCenterFloatOverlayWindow.show(context)
                com.slideindex.app.overlay.WidgetPopupOverlayWindow.dismiss()
              }
            },
          )
          BuiltinComponentCatalog.TYPE_CLIPBOARD -> ClipboardCard()
          BuiltinComponentCatalog.TYPE_APP_LAUNCHER ->
            com.slideindex.app.widget.component.launcher.AppLauncherCard(
              onDismissHost = {
                postComponentCallback {
                  com.slideindex.app.overlay.WidgetPopupOverlayWindow.dismiss()
                }
              },
            )
          BuiltinComponentCatalog.TYPE_RUNNING_STATUS ->
            com.slideindex.app.widget.component.RunningStatusCard(
              onDismissHost = {
                postComponentCallback {
                  com.slideindex.app.overlay.WidgetPopupOverlayWindow.dismiss()
                }
              },
            )
          BuiltinComponentCatalog.TYPE_IMAGE_SEARCH ->
            com.slideindex.app.widget.component.imagesearch.ImageSearchCard(
              onHideHostForCapture = {
                // 先同步隐掉面板视图，避免等待 postComponentCallback + scheduleCleanup 两拍才消失导致被截进图里。
                com.slideindex.app.overlay.WidgetPopupOverlayWindow.hideImmediatelyForCapture()
                postComponentCallback {
                  com.slideindex.app.overlay.WidgetPopupOverlayWindow.dismiss()
                }
              },
              onRestoreHostAfterCapture = {
                com.slideindex.app.widget.component.imagesearch.ImageSearchFloatOverlayWindow.show(context)
              },
              onDragStarted = {
                com.slideindex.app.overlay.WidgetPopupOverlayWindow.hideForExternalDrag()
              },
            )
          BuiltinComponentCatalog.TYPE_PHOTO_COLLAGE ->
            com.slideindex.app.widget.component.collage.PhotoCollageCard(
              onHideHostForPicker = {
                com.slideindex.app.overlay.WidgetPopupOverlayWindow.suspendForPickerOverlay()
              },
              onShowHostAfterPicker = {
                com.slideindex.app.overlay.WidgetPopupOverlayWindow.resumeAfterPickerOverlay()
              },
            )
          BuiltinComponentCatalog.TYPE_BRIGHTNESS_VOLUME ->
            com.slideindex.app.widget.component.brightnessvolume.BrightnessVolumeCard()
          BuiltinComponentCatalog.TYPE_CARRIER_USAGE ->
            com.slideindex.app.widget.component.carrier.CarrierUsageCard()
          BuiltinComponentCatalog.TYPE_AI_TRANSLATION ->
            com.slideindex.app.widget.component.aitranslate.AiTranslationCard(
              onInputFocusChanged = { active ->
                com.slideindex.app.overlay.WidgetPopupOverlayWindow.setInlineInputActive(active)
              },
              onStartExternalDrag = {
                com.slideindex.app.overlay.WidgetPopupOverlayWindow.hideForExternalDrag()
              },
              onDismissHostForScreenTranslate = {
                postComponentCallback {
                  com.slideindex.app.overlay.WidgetPopupOverlayWindow.dismiss()
                }
              },
            )
          else -> if (BuiltinComponentCatalog.isCustomComponentType(item.componentType)) {
            val settings = com.slideindex.app.overlay.panels.PanelRuntimeHooks
              .settingsSnapshot?.invoke(context) ?: com.slideindex.app.settings.AppSettings()
            com.slideindex.app.widget.component.CustomWidgetComponentCard(
              config = com.slideindex.app.widget.component.resolveCustomWidgetConfig(
                item.componentType,
                settings,
              ),
              settings = settings,
              // 小组件面板内一律强制透明、去掉内层竖向滚动并走嵌入模式，确保外层可正常上下滚动/左右切页。
              scrollable = false,
              showCardBackground = false,
              embeddedInPanel = true,
            )
          } else {
            HotNewsCard(
              componentType = item.componentType,
              // 组件卡片回调统一由本容器延后一拍再执行：它们会关面板（拆掉这个 ComposeView），
              // 在 pointer 分发栈里同步拆会让 Compose 对已 resume 的手势协程再 resume 一次
              // （"Already resumed"）。
              onOpenItem = { item ->
                postComponentCallback {
                  // 内置详情页与浏览器都走同一条启动入口；发送成功后才收起面板。
                  if (openHotNewsItem(context, item)) {
                    com.slideindex.app.overlay.WidgetPopupOverlayWindow.dismiss()
                  }
                }
              },
              onOpenFloat = {
                postComponentCallback {
                  com.slideindex.app.widget.component.HotNewsFloatOverlayWindow.show(context)
                  com.slideindex.app.overlay.WidgetPopupOverlayWindow.dismiss()
                }
              },
              onDragStarted = {
                com.slideindex.app.overlay.WidgetPopupOverlayWindow.hideForExternalDrag()
              },
            )
          }
        }
      }
      addView(composeView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    if (hostView != null && item.itemType == ITEM_TYPE_WIDGET) {
      attachHostWhenReady(hostView)
    }

    val hitBtnSize = (28 * density).roundToInt()
    val visibleCircleSize = (14 * density).roundToInt()
    val circleInset = (hitBtnSize - visibleCircleSize) / 2
    val chromeBtnSize = (20 * density).roundToInt()
    val chromeMargin = (2 * density).roundToInt()
    deleteButton = View(context).apply {
      background = android.graphics.drawable.InsetDrawable(
        GradientDrawable().apply {
          shape = GradientDrawable.OVAL
          setColor(0xFFFF0000.toInt())
        },
        circleInset,
      )
      contentDescription = "Delete"
      val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 1.4f * density
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
      }
      setWillNotDraw(false)
      tag = crossPaint
      setOnClickListener { onDelete?.invoke() }
    }
    addView(
      deleteButton,
      LayoutParams(hitBtnSize, hitBtnSize).apply {
        gravity = Gravity.TOP or Gravity.END
      },
    )

    resizeHandle = ResizeHandleView(context).apply {
      @SuppressLint("ClickableViewAccessibility") // Resize drag handle; not a click target
      setOnTouchListener(ResizeTouchListener())
    }
    addView(
      resizeHandle,
      LayoutParams(hitBtnSize, hitBtnSize).apply {
        gravity = Gravity.BOTTOM or Gravity.END
      },
    )

    configureButton = View(context).apply {
      background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(0xCC333333.toInt())
      }
      setWillNotDraw(false)
      setOnClickListener { onConfigure?.invoke() }
    }
    addView(
      configureButton,
      LayoutParams(chromeBtnSize, chromeBtnSize).apply {
        gravity = Gravity.TOP or Gravity.START
        topMargin = chromeMargin
        marginStart = chromeMargin
      },
    )

    // 12.3 中央铅笔编辑钮：24dp 可见黑 60% 圆 + 12dp ic_iconoir_edit_pencil，短按打开配置、长按仍可拖动。
    val pencilSize = (24 * density).roundToInt()
    editPencilButton = View(context).apply {
      background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(0x99000000.toInt())
      }
      contentDescription = context.getString(R.string.widget_card_edit)
      isClickable = false
      isFocusable = false
    }
    addView(
      editPencilButton,
      LayoutParams(pencilSize, pencilSize).apply {
        gravity = Gravity.CENTER
      },
    )

    // 12.7 堆叠管理蓝色胶囊钮（层叠图标 + 数量）：编辑态且当前槽位已堆叠（count > 1）时显示于左上角。
    val stackPillW = (44 * density).roundToInt()
    val stackPillH = (26 * density).roundToInt()
    val stackPillVertInset = (3 * density).roundToInt()
    val stackPillHorzInset = (2 * density).roundToInt()
    stackManageButton = View(context).apply {
      background = android.graphics.drawable.InsetDrawable(
        GradientDrawable().apply {
          shape = GradientDrawable.RECTANGLE
          cornerRadius = 11f * density
          setColor(0xFF2563EB.toInt())
        },
        stackPillHorzInset,
        stackPillVertInset,
        stackPillHorzInset,
        stackPillVertInset,
      )
      contentDescription = context.getString(R.string.widget_stack_manage)
      setWillNotDraw(false)
      setOnClickListener {
        if (item.isStacked) onStackManage?.invoke(item.stackId)
      }
    }
    addView(
      stackManageButton,
      LayoutParams(stackPillW, stackPillH).apply {
        gravity = Gravity.TOP or Gravity.START
        topMargin = (2 * density).roundToInt()
        marginStart = (2 * density).roundToInt()
      },
    )

    // 12.7 编辑态中下部「1/2」圆形指示钮：点击可切换查看堆叠内下一张组件。
    val indexBtnSize = (28 * density).roundToInt()
    stackIndexButton = android.widget.TextView(context).apply {
      background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(0xBF000000.toInt())
      }
      setTextColor(Color.WHITE)
      setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 10f)
      typeface = android.graphics.Typeface.DEFAULT_BOLD
      gravity = Gravity.CENTER
      includeFontPadding = false
      contentDescription = context.getString(R.string.widget_stack_next)
      setOnClickListener { onCycleStack?.invoke() }
    }
    addView(
      stackIndexButton,
      LayoutParams(indexBtnSize, indexBtnSize).apply {
        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        bottomMargin = (10 * density).roundToInt()
      },
    )

    setEditMode(false)
  }

  /** 全局「显示图标名称」开关变化时由画布下发；只改自己的排版，不动 span/网格。 */
  fun setAppLabelsVisible(visible: Boolean) {
    if (showAppLabels == visible) return
    showAppLabels = visible
    requestLayout()
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    // 必须在测量子视图之前算好格内尺寸与留白（对齐一墨 e62.java 10.1 / 10.3）。
    val w = MeasureSpec.getSize(widthMeasureSpec)
    val h = MeasureSpec.getSize(heightMeasureSpec)
    applyAppCellSizing(cardWidthPx = w, cardHeightPx = h)
    applyBuiltinCardPadding(cardWidthPx = w, cardHeightPx = h)
    super.onMeasure(widthMeasureSpec, heightMeasureSpec)
  }

  /**
   * 对齐一墨 `e62.java` 10.1：
   * 以 60dp 单元格为基准算缩放系数 `scale`：
   * - 有标签：图标 `35×scale`、间距 `6×scale`、横向 padding `8×scale`、纵向 0、标签约 `-4×scale` 上移；
   * - 无标签：图标 `48×scale`、四边 padding `6×scale`。
   */
  private fun applyAppCellSizing(cardWidthPx: Int, cardHeightPx: Int) {
    val icon = appIconView ?: return
    val label = appLabelView ?: return
    val content = appContentView ?: return
    if (cardWidthPx <= 0 || cardHeightPx <= 0) return

    val spanX = item.spanX.coerceAtLeast(1)
    val cellWidthPx = (cardWidthPx / spanX).coerceAtLeast(1)
    // 12.6：图标缩放跟随 min(spanX, spanY) * min(cellW, cellH) / 60dp，
    // 直接使用卡片短边而非单格宽，使 2×2 等大跨格 App/动作图标自动等比放大。
    val scale = (minOf(cardWidthPx, cardHeightPx) / (60f * density)).coerceAtLeast(0.4f)

    val labelWithGapHorizontalPad = (8f * scale * density).roundToInt()
    val maxLabelWidthPx = (cardWidthPx - labelWithGapHorizontalPad * 2).coerceAtLeast(1)
    // 对齐一墨 e62.java:4956 k16.u(f10 * 8.0f)：标签字号按 8sp × scale 计算，必须在 measure 前更新。
    label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 8f * scale)
    label.measure(
      MeasureSpec.makeMeasureSpec(maxLabelWidthPx, MeasureSpec.AT_MOST),
      MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
    )
    val labelHeightPx = label.measuredHeight
    var showLabel = showAppLabels && label.text.isNotEmpty() && labelHeightPx > 0
    // 原先 6dp×scale 占位再 translationY=-4dp×scale 只改绘制不改占位，导致视觉整体偏上；
    // 直接使用真实视觉间距 2dp×scale 并将 translationY 归零，保证上下对称居中。
    val gapPx = (2f * scale * density).roundToInt()
    val minIconPx = (20 * density).roundToInt()
    var iconSizePx = (35f * scale * density).roundToInt().coerceAtLeast(1)

    if (showLabel) {
      val fitPx = cardHeightPx - gapPx - labelHeightPx
      if (fitPx < minIconPx) {
        // 格子确实放不下标签：宁可只画图标，也不让文字被裁。
        showLabel = false
      } else {
        iconSizePx = minOf(iconSizePx, fitPx, maxLabelWidthPx).coerceAtLeast(1)
      }
    }
    if (!showLabel) {
      val noLabelPad = (6f * scale * density).roundToInt()
      val maxNoLabelIcon = minOf(
        (cardWidthPx - noLabelPad * 2).coerceAtLeast(1),
        (cardHeightPx - noLabelPad * 2).coerceAtLeast(1),
      )
      iconSizePx = minOf((48f * scale * density).roundToInt(), maxNoLabelIcon).coerceAtLeast(1)
      if (content.paddingLeft != noLabelPad || content.paddingTop != noLabelPad ||
        content.paddingRight != noLabelPad || content.paddingBottom != noLabelPad
      ) {
        content.setPadding(noLabelPad, noLabelPad, noLabelPad, noLabelPad)
      }
      label.translationY = 0f
    } else {
      if (content.paddingLeft != labelWithGapHorizontalPad || content.paddingTop != 0 ||
        content.paddingRight != labelWithGapHorizontalPad || content.paddingBottom != 0
      ) {
        content.setPadding(labelWithGapHorizontalPad, 0, labelWithGapHorizontalPad, 0)
      }
      val labelLp = label.layoutParams as? android.widget.LinearLayout.LayoutParams
      if (labelLp != null && labelLp.topMargin != gapPx) {
        labelLp.topMargin = gapPx
        label.layoutParams = labelLp
      }
      label.translationY = 0f
    }

    val params = icon.layoutParams
    if (params.width != iconSizePx || params.height != iconSizePx) {
      params.width = iconSizePx
      params.height = iconSizePx
      icon.layoutParams = params
    }
    val labelVisibility = if (showLabel) View.VISIBLE else View.GONE
    if (label.visibility != labelVisibility) label.visibility = labelVisibility
    // 隐藏文字后，名称改由容器朗读（否则无障碍只剩一个无名图标）。
    val description = if (showLabel) null else item.label.ifBlank { null }
    if (content.contentDescription != description) content.contentDescription = description
  }

  /**
   * 对齐一墨 `e62.java` 10.3（内置 Compose 卡片分支）：
   * `fMax = 8dp / max(spanX * 90dp / availW, spanY * 90dp / availH, 1)`，四边统一留白。
   * 系统 AppWidget（`scalableFrame`）按 10.2 保持 0 内缩铺满 span。
   */
  private fun applyBuiltinCardPadding(cardWidthPx: Int, cardHeightPx: Int) {
    val compose = componentComposeView ?: return
    if (cardWidthPx <= 0 || cardHeightPx <= 0) return
    val availWidthDp = (cardWidthPx / density).coerceAtLeast(1f)
    val availHeightDp = (cardHeightPx / density).coerceAtLeast(1f)
    val denom = maxOf(
      (item.spanX.coerceAtLeast(1) * 90f) / availWidthDp,
      (item.spanY.coerceAtLeast(1) * 90f) / availHeightDp,
      1f,
    )
    val padPx = ((8f / denom) * density).roundToInt().coerceAtLeast(0)
    if (compose.paddingLeft != padPx || compose.paddingTop != padPx ||
      compose.paddingRight != padPx || compose.paddingBottom != padPx
    ) {
      compose.setPadding(padPx, padPx, padPx, padPx)
    }
  }

  fun syncItem(newItem: WidgetPanelItem) {
    if (item == newItem) return
    item = newItem
    previewSpanX = newItem.spanX
    previewSpanY = newItem.spanY
    requestLayout()
  }

  fun attachHostView(hostView: AppWidgetHostView) {
    loadingPlaceholder.visibility = GONE
    scalableFrame.visibility = VISIBLE
    scalableFrame.bindWidget(hostView, item.appWidgetId, item.spanX, item.spanY)
    hostEverBound = true
    updateHostLongClickHandling(editModeEnabled)
    updateScalableTargetFromContainer()
    scalableFrame.commitHostLayout()
  }

  private fun ensureHostViewAttached() {
    if (scalableFrame.isNotEmpty()) return
    if (!hostEverBound) return
    val hostView = WidgetPopupHost.obtainHostView(context, item.appWidgetId) ?: return
    loadingPlaceholder.visibility = GONE
    scalableFrame.visibility = VISIBLE
    scalableFrame.bindWidget(hostView, item.appWidgetId, layoutSpanX(), layoutSpanY())
    updateHostLongClickHandling(editModeEnabled)
    updateScalableTargetFromContainer()
    scalableFrame.commitHostLayout(force = true)
  }

  private fun attachHostWhenReady(hostView: AppWidgetHostView) {
    loadingPlaceholder.visibility = GONE
    scalableFrame.visibility = VISIBLE
    hostEverBound = true
    updateScalableTargetFromContainer()
    scalableFrame.commitHostLayout()
  }

  fun setEditMode(enabled: Boolean) {
    editModeEnabled = enabled
    if (!enabled) {
      clearResizePreview()
      stackTargetHighlighted = false
    }
    deleteButton.visibility = if (enabled) VISIBLE else GONE
    resizeHandle.visibility = if (enabled) VISIBLE else GONE
    val isAppLike = item.itemType == ITEM_TYPE_APP ||
      item.itemType == ITEM_TYPE_SHORTCUT ||
      item.itemType == ITEM_TYPE_ACTION
    editPencilButton.visibility = if (enabled && isAppLike) VISIBLE else GONE
    val showStackChrome = enabled && stackCount > 1 && item.isStacked
    stackManageButton.visibility = if (showStackChrome) VISIBLE else GONE
    stackIndexButton.visibility = if (showStackChrome) VISIBLE else GONE
    if (showStackChrome) {
      stackIndexButton.text = "${stackActiveIndex + 1}/$stackCount"
    }
    if (isAppLike) {
      configureButton.visibility = GONE
    } else {
      scalableFrame.setWidgetTouchEnabled(true)
      updateHostLongClickHandling(enabled)

      val info = WidgetPopupHost.providerInfo(context, item.appWidgetId)
      val hasConfigure = info?.configure != null
      configureButton.visibility = if (enabled && hasConfigure && stackCount <= 1) VISIBLE else GONE
    }
    invalidate()
  }

  fun setStackIndicator(activeIndex: Int, count: Int) {
    val changed = stackActiveIndex != activeIndex || stackCount != count
    stackActiveIndex = activeIndex.coerceAtLeast(0)
    stackCount = count.coerceAtLeast(1)
    val showStackChrome = editModeEnabled && stackCount > 1 && item.isStacked
    stackManageButton.visibility = if (showStackChrome) VISIBLE else GONE
    stackIndexButton.visibility = if (showStackChrome) VISIBLE else GONE
    if (showStackChrome) {
      stackIndexButton.text = "${stackActiveIndex + 1}/$stackCount"
    }
    if (changed) invalidate()
  }

  fun setStackTargetHighlighted(highlighted: Boolean) {
    if (stackTargetHighlighted == highlighted) return
    stackTargetHighlighted = highlighted
    invalidate()
  }

  private fun updateHostLongClickHandling(editMode: Boolean) {
    val hostView = if (scalableFrame.isNotEmpty()) scalableFrame.getChildAt(0) else null
    if (hostView == null) return
    // 浏览态不抢小组件自己的长按（有的 widget 长按会出菜单/配置），
    // 编辑态的拖动由画布处理，宿主这里也不再额外吞事件。
    hostView.isLongClickable = false
    hostView.setOnLongClickListener(null)
  }

  private fun drawEditOutline(canvas: Canvas) {
    if (stackTargetHighlighted) {
      val half = stackHighlightStrokePaint.strokeWidth / 2f
      val rect = RectF(half, half, width - half, height - half)
      canvas.drawRoundRect(rect, cardCornerRadiusPx, cardCornerRadiusPx, stackHighlightFillPaint)
      canvas.drawRoundRect(rect, cardCornerRadiusPx, cardCornerRadiusPx, stackHighlightStrokePaint)
      return
    }
    val half = editOutlinePaint.strokeWidth / 2f
    val rect = RectF(half, half, width - half, height - half)
    canvas.drawRoundRect(rect, cardCornerRadiusPx, cardCornerRadiusPx, editFillPaint)
    canvas.drawRoundRect(rect, cardCornerRadiusPx, cardCornerRadiusPx, editOutlinePaint)
  }

  fun canContentScrollAtPoint(cardLocalX: Float, cardLocalY: Float, axis: Int, delta: Float): Boolean {
    // 编辑态由画布接管拖动/缩放，组件内容不参与滚动与手势判定。
    if (editModeEnabled) {
      return false
    }
    if (item.itemType == ITEM_TYPE_COMPONENT) {
      // 内置组件卡片用统一的 probe 契约回答「这一下该谁滚」：命中可滚区域且该方向
      // 还有余量才由卡片接管；区域外 / 到边界一律交还面板（翻页与整页滚动）。
      (componentComposeView?.getTag(WIDGET_SCROLL_PROBE_TAG) as? WidgetScrollProbe)
        ?.let { return it.canScroll(cardLocalX, cardLocalY, axis, delta) }
    }
    val hostRoot = hostRoot() ?: return false
    val (hostX, hostY) = toHostLocalCoords(cardLocalX, cardLocalY) ?: return false
    return WidgetTouchScrollUtils.canScrollAtPoint(hostRoot, hostX, hostY, axis, delta)
  }

  fun shouldReceiveTouchAtPoint(cardLocalX: Float, cardLocalY: Float): Boolean {
    if (isTouchOnChrome(cardLocalX, cardLocalY)) {
      return false
    }
    // 编辑态下组件卡片不再吞触摸：否则长按会被 ComposeView 吃掉，画布收不到拖动。
    if (editModeEnabled) {
      return false
    }
    if (item.itemType == ITEM_TYPE_COMPONENT && componentComposeView != null) return true
    val hostRoot = hostRoot() ?: return false
    val (hostX, hostY) = toHostLocalCoords(cardLocalX, cardLocalY) ?: return false
    return WidgetTouchScrollUtils.hasScrollableOrInteractiveContentAtPoint(hostRoot, hostX, hostY)
  }

  /**
   * 组件卡片对外回调（`onOpen` / `onOpenFloat`）的唯一延后入口。
   *
   * 这些回调会关面板、连带拆掉这个 ComposeView；如果就在 Compose 的 pointer 分发栈里拆，
   * 正在 resume 的手势协程会被再 resume 一次（`IllegalStateException: Already resumed`）。
   * 统一由容器 post 一拍，等当前输入事件分发结束再执行。
   */
  private fun postComponentCallback(block: () -> Unit) {
    post { block() }
  }

  /**
   * 让卡片内部正在按压的内容收到一次 `ACTION_CANCEL`。
   *
   * 画布在横向手势越过 slop 后判定「这次按压已经变成拖动/翻页」，但被接管的子级不一定收得到
   * 取消事件：`detectTapGestures` 的长按计时器不会自己停，一路跑到超时就变成「横向滑一下却
   * 误触长按」（热点资讯卡片会直接弹出浮窗）。
   *
   * 组件卡片（[componentComposeView]）与原生小组件宿主（[scalableFrame] 的 child）走同一个
   * 入口 [hostRoot]，由画布在接管那一刻调用，每个手势只调一次。
   */
  fun cancelPressedContent() {
    val target = hostRoot()
    if (target == null) return
    val cancel = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
    runCatching { target.dispatchTouchEvent(cancel) }
    cancel.recycle()
  }

  private fun hostRoot(): View? = when {
    item.itemType == ITEM_TYPE_COMPONENT -> componentComposeView
    scalableFrame.isNotEmpty() -> scalableFrame.getChildAt(0)
    else -> null
  }

  private fun toHostLocalCoords(cardLocalX: Float, cardLocalY: Float): Pair<Float, Float>? {
    val hostRoot = hostRoot() ?: return null
    if (hostRoot === componentComposeView) return cardLocalX to cardLocalY
    val frameX = cardLocalX - scalableFrame.left + scalableFrame.scrollX
    val frameY = cardLocalY - scalableFrame.top + scalableFrame.scrollY
    val leftOffset = (scalableFrame.width - scalableFrame.renderWidthPx) / 2f
    val topOffset = (scalableFrame.height - scalableFrame.renderHeightPx) / 2f
    val scale = if (scalableFrame.scaleVal > 0f) scalableFrame.scaleVal else 1f
    // 旧算式（按原点缩放）保留一份，仅用于探针对比，确认后随探针一起删除。
    val oldHostX = (frameX - leftOffset - hostRoot.translationX) / scale
    val oldHostY = (frameY - topOffset - hostRoot.translationY) / scale
    // 子视图是「以自身中心为轴心」缩放的（见 ScalableFrameLayout.onLayout 的 pivot = renderWidthPx/2），
    // 逆变换必须绕中心算，不能按原点缩放再平移，否则 scale < 1 时会整体偏移。
    // 视觉中心 = leftOffset + renderWidthPx/2 = scalableFrame.width/2。
    val hostX = scalableFrame.renderWidthPx / 2f +
      (frameX - scalableFrame.width / 2f - hostRoot.translationX) / scale
    val hostY = scalableFrame.renderHeightPx / 2f +
      (frameY - scalableFrame.height / 2f - hostRoot.translationY) / scale
    WidgetPanelProbe.coordDelta(cardLocalX, cardLocalY, oldHostX, oldHostY, hostX, hostY, scale)
    return hostX to hostY
  }

  fun isTouchOnChrome(localX: Float, localY: Float): Boolean {
    // 1×1 格子里中央铅笔钮可能与右上删除/右下缩放的热区重叠；命中铅笔钮时优先走编辑/长按拖动。
    if (isTouchOnEditPencil(localX, localY)) return false
    if (deleteButton.isVisible && isPointInView(deleteButton, localX, localY)) return true
    if (resizeHandle.isVisible && isPointInView(resizeHandle, localX, localY)) return true
    if (configureButton.isVisible && isPointInView(configureButton, localX, localY)) return true
    if (stackManageButton.isVisible && isPointInView(stackManageButton, localX, localY)) return true
    if (stackIndexButton.isVisible && isPointInView(stackIndexButton, localX, localY)) return true
    return false
  }

  /** 中央铅笔钮不拦截长按拖动，仅用于判断短按抬手是否打开格子配置页。 */
  fun isTouchOnEditPencil(localX: Float, localY: Float): Boolean {
    if (!editModeEnabled || !editPencilButton.isVisible) return false
    return localX >= editPencilButton.left &&
      localX <= editPencilButton.right &&
      localY >= editPencilButton.top &&
      localY <= editPencilButton.bottom
  }

  fun performEditPencilClick() {
    onEditItem?.invoke()
  }

  /**
   * 浏览态长按触发格子配置的 `longPressActionPayload`。
   * 返回 `true` 表示已消费本次长按（不进入编辑模式）；未配置或解析失败则返回 `false`。
   */
  fun performLongPressAction(): Boolean {
    if (editModeEnabled || item.longPressActionPayload.isBlank()) return false
    return executeConfiguredAction(
      rawPayload = item.longPressActionPayload,
      launchMode = item.longPressLaunchMode,
      isLongPress = true,
    )
  }

  private fun executeConfiguredAction(
    rawPayload: String,
    launchMode: Int,
    isLongPress: Boolean = false,
  ): Boolean {
    val parsedAction = com.slideindex.app.launcher.QuickLauncherItemCodec.parseActionPayload(rawPayload)
      ?: rawPayload.toIntOrNull()?.let { id ->
        runCatching {
          com.slideindex.app.gesture.GestureAction.from(
            com.slideindex.app.gesture.GestureActionType.fromId(id),
            "",
          )
        }.getOrNull()
      }
      ?: return false
    val action = if (parsedAction is com.slideindex.app.gesture.GestureAction.LaunchApp) {
      when (launchMode) {
        WidgetPanelItem.LAUNCH_MODE_FULLSCREEN ->
          parsedAction.copy(windowMode = com.slideindex.app.gesture.LaunchWindowMode.ALWAYS_FULLSCREEN)
        WidgetPanelItem.LAUNCH_MODE_FREEFORM ->
          parsedAction.copy(windowMode = com.slideindex.app.gesture.LaunchWindowMode.ALWAYS_FREE_WINDOW)
        else -> parsedAction
      }
    } else {
      parsedAction
    }
    com.slideindex.app.overlay.WidgetPopupOverlayWindow.dismiss()
    val settings = com.slideindex.app.overlay.panels.PanelRuntimeHooks.settingsSnapshot?.invoke(context)
      ?: com.slideindex.app.settings.AppSettings()
    if (action is com.slideindex.app.gesture.GestureAction.LaunchApp &&
      launchMode == WidgetPanelItem.LAUNCH_MODE_FREEFORM &&
      action.cloneUserId <= 0
    ) {
      com.slideindex.app.util.FreeWindowLauncher.launchPackageInFreeWindow(
        context = context,
        packageName = action.packageName,
        settings = settings,
      )
      return true
    }
    val runner = com.slideindex.app.overlay.panels.PanelRuntimeHooks.gestureActionRunner
    val effectiveLongPressArmed = if (launchMode == WidgetPanelItem.LAUNCH_MODE_FULLSCREEN) false else isLongPress
    if (runner != null) {
      runner.run(
        action = action,
        settings = settings,
        longPressArmed = effectiveLongPressArmed,
        anchorRawX = null,
        anchorRawY = null,
        panelSide = null,
      )
    } else {
      com.slideindex.app.service.SlideIndexAccessibilityService.perform(action)
    }
    return true
  }

  private fun isPointInView(view: View, localX: Float, localY: Float): Boolean {
    val pad = 6f * density
    return localX >= view.left - pad &&
      localX <= view.right + pad &&
      localY >= view.top - pad &&
      localY <= view.bottom + pad
  }

  private fun requestDisallowInterceptAllParents(disallow: Boolean) {
    var current: android.view.ViewParent? = parent
    while (current != null) {
      current.requestDisallowInterceptTouchEvent(disallow)
      current = current.parent
    }
  }

  fun isPreviewingResize(): Boolean = previewingResize

  fun previewLayoutWidthPx(gridStepPx: Int): Int {
    if (previewingResize && previewWidthPx > 0) return previewWidthPx
    return layoutSpanX() * gridStepPx.coerceAtLeast(1)
  }

  fun previewLayoutHeightPx(gridStepPx: Int): Int {
    if (previewingResize && previewHeightPx > 0) return previewHeightPx
    return layoutSpanY() * gridStepPx.coerceAtLeast(1)
  }

  fun updateScalableTargetFromContainer() {
    val totalCols = (parent as? WidgetCanvasLayout)?.pageColumnCount ?: 4
    scalableFrame.setTotalColumns(totalCols)
    scalableFrame.applySpan(layoutSpanX(), layoutSpanY())
  }

  fun applyResizePreview(spanX: Int, spanY: Int, widthPx: Int, heightPx: Int) {
    if (
      previewSpanX == spanX &&
      previewSpanY == spanY &&
      previewWidthPx == widthPx &&
      previewHeightPx == heightPx
    ) {
      return
    }
    previewSpanX = spanX
    previewSpanY = spanY
    previewWidthPx = widthPx
    previewHeightPx = heightPx
    if (!previewingResize) {
      previewingResize = true
      scalableFrame.setResizing(true)
    }
    (parent as? View)?.requestLayout()
    (parent as? WidgetCanvasLayout)?.notifyResizePreviewChanged()
    if (spanX != lastDebouncedCommitSpanX || spanY != lastDebouncedCommitSpanY) {
      lastDebouncedCommitSpanX = spanX
      lastDebouncedCommitSpanY = spanY
      scheduleDebouncedHostLayoutCommit()
    }
  }

  private fun scheduleDebouncedHostLayoutCommit() {
    pendingHostLayoutCommit?.let { removeCallbacks(it) }
    pendingHostLayoutCommit = Runnable {
      pendingHostLayoutCommit = null
      if (width <= 0 || height <= 0) return@Runnable
      updateScalableTargetFromContainer()
      scalableFrame.commitHostLayout(force = true)
    }.also { postDelayed(it, 80) }
  }

  private fun cancelPendingHostLayoutCommit() {
    pendingHostLayoutCommit?.let { removeCallbacks(it) }
    pendingHostLayoutCommit = null
    lastDebouncedCommitSpanX = -1
    lastDebouncedCommitSpanY = -1
  }

  fun previewResize(spanX: Int, spanY: Int, gridStepPx: Int) {
    val step = gridStepPx.coerceAtLeast(1)
    applyResizePreview(spanX, spanY, spanX * step, spanY * step)
  }

  fun clearResizePreview() {
    resizeSnapAnimator?.cancel()
    resizeSnapAnimator = null
    cancelPendingHostLayoutCommit()
    if (!previewingResize) return
    previewingResize = false
    previewSpanX = item.spanX
    previewSpanY = item.spanY
    previewWidthPx = 0
    previewHeightPx = 0
    scalableFrame.setResizing(false)
    scalableFrame.commitHostLayout()
    updateScalableTargetFromContainer()
    (parent as? View)?.requestLayout()
    (parent as? WidgetCanvasLayout)?.notifyResizePreviewChanged()
  }

  fun layoutSpanX(): Int = if (previewingResize) previewSpanX else item.spanX

  fun layoutSpanY(): Int = if (previewingResize) previewSpanY else item.spanY

  fun refreshWidgetLayout(force: Boolean = false) {
    ensureHostViewAttached()
    updateScalableTargetFromContainer()
    scalableFrame.commitHostLayout(force = force)
    requestLayout()
  }

  private fun runAfterNextLayout(block: () -> Unit) {
    if (isAttachedToWindow && width > 0 && height > 0 && !isLayoutRequested) {
      block()
      return
    }
    viewTreeObserver.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
      override fun onGlobalLayout() {
        viewTreeObserver.removeOnGlobalLayoutListener(this)
        block()
      }
    })
  }

  private fun finishResize(newSpanX: Int, newSpanY: Int, sizeChanged: Boolean, onComplete: (() -> Unit)? = null) {
    resizeSnapAnimator?.cancel()
    val canvas = parent as? WidgetCanvasLayout
    val step = canvas?.gridStepPx?.coerceAtLeast(1) ?: 1
    val targetW = newSpanX * step
    val targetH = newSpanY * step
    val startW = previewLayoutWidthPx(step)
    val startH = previewLayoutHeightPx(step)
    val needsSnapAnim = startW != targetW || startH != targetH

    if (needsSnapAnim) {
      previewSpanX = newSpanX
      previewSpanY = newSpanY
      resizeSnapAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 120L
        interpolator = DecelerateInterpolator()
        addUpdateListener { anim ->
          val t = anim.animatedValue as Float
          previewWidthPx = (startW + (targetW - startW) * t).roundToInt()
          previewHeightPx = (startH + (targetH - startH) * t).roundToInt()
          (parent as? View)?.requestLayout()
        }
        addListener(object : android.animation.AnimatorListenerAdapter() {
          override fun onAnimationEnd(animation: android.animation.Animator) {
            resizeSnapAnimator = null
            completeFinishResize(newSpanX, newSpanY, sizeChanged, onComplete)
          }

          override fun onAnimationCancel(animation: android.animation.Animator) {
            resizeSnapAnimator = null
            completeFinishResize(newSpanX, newSpanY, sizeChanged, onComplete)
          }
        })
        start()
      }
      return
    }
    completeFinishResize(newSpanX, newSpanY, sizeChanged, onComplete)
  }

  private fun completeFinishResize(
    newSpanX: Int,
    newSpanY: Int,
    sizeChanged: Boolean,
    onComplete: (() -> Unit)? = null,
  ) {
    cancelPendingHostLayoutCommit()
    if (sizeChanged) {
      syncItem(item.copy(spanX = newSpanX, spanY = newSpanY))
    } else {
      previewSpanX = item.spanX
      previewSpanY = item.spanY
    }
    previewWidthPx = 0
    previewHeightPx = 0
    previewingResize = false
    scalableFrame.setResizing(false)
    scalableFrame.resetHostSizeCache()
    (parent as? View)?.requestLayout()
    (parent as? WidgetCanvasLayout)?.notifyResizePreviewChanged()
    runAfterNextLayout {
      ensureHostViewAttached()
      updateScalableTargetFromContainer()
      scalableFrame.commitHostLayout(force = true)
      if (sizeChanged) {
        onResize?.invoke(newSpanX, newSpanY)
      }
      onComplete?.invoke()
    }
  }

  /**
   * 分发触摸时给面板的 [com.slideindex.app.overlay.OverlayComposeOwner] 打一个
   * 「正处在事件分发栈里」的标记。
   *
   * 卡片点击回调会关面板并销毁 Composition；`ComposeView` 是 final 类、没法在共享工厂里
   * 包一层，所以在容器侧标记：owner 的 `destroy()` 看到这个标记就把销毁挪到下一拍，
   * 避免 Compose 对正在 resume 的手势协程再 resume 一次（`Already resumed`）。
   */
  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    if (panelComposeOwner == null) {
      panelComposeOwner = findViewTreeLifecycleOwner()
        as? com.slideindex.app.overlay.OverlayComposeOwner
    }
    val owner = panelComposeOwner ?: return super.dispatchTouchEvent(event)
    owner.beginTouchDispatch()
    try {
      return super.dispatchTouchEvent(event)
    } finally {
      owner.endTouchDispatch()
    }
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    super.onLayout(changed, left, top, right, bottom)
    if (width <= 0 || height <= 0) return
    ensureHostViewAttached()
    updateScalableTargetFromContainer()
    if (!previewingResize) {
      scalableFrame.commitHostLayout()
    }
  }

  override fun dispatchDraw(canvas: Canvas) {
    super.dispatchDraw(canvas)
    if (editModeEnabled) {
      drawEditOutline(canvas)
    }
    if (editModeEnabled && deleteButton.isVisible) {
      val paint = deleteButton.tag as? Paint ?: return
      val cx = deleteButton.left + deleteButton.width / 2f
      val cy = deleteButton.top + deleteButton.height / 2f
      val r = 3f * density // 14dp 红圆内精致白叉（斜线半边约 3dp）
      canvas.drawLine(cx - r, cy - r, cx + r, cy + r, paint)
      canvas.drawLine(cx + r, cy - r, cx - r, cy + r, paint)
    }
    if (editModeEnabled && configureButton.isVisible) {
      drawGearIcon(
        canvas,
        configureButton.left + configureButton.width / 2f,
        configureButton.top + configureButton.height / 2f,
        configureButton.width * 0.28f,
      )
    }
    if (editModeEnabled && editPencilButton.isVisible) {
      val drawable = editPencilDrawable
      if (drawable != null) {
        val iconPx = (12f * density).roundToInt()
        val cx = editPencilButton.left + editPencilButton.width / 2
        val cy = editPencilButton.top + editPencilButton.height / 2
        drawable.setBounds(cx - iconPx / 2, cy - iconPx / 2, cx + iconPx / 2, cy + iconPx / 2)
        drawable.draw(canvas)
      }
    }
    if (editModeEnabled && stackManageButton.isVisible) {
      drawStackBadgeIcon(
        canvas,
        stackManageButton.left + stackManageButton.width / 2f,
        stackManageButton.top + stackManageButton.height / 2f,
        5f * density,
      )
    }
    if (stackCount > 1 && item.isStacked) {
      drawStackIndicatorDots(canvas)
    }
  }

  private fun drawStackBadgeIcon(canvas: Canvas, cx: Float, cy: Float, r: Float) {
    val iconCx = cx - 7f * density
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      style = Paint.Style.STROKE
      strokeWidth = 1.25f * density
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
    }
    canvas.drawRoundRect(
      iconCx - r * 0.85f,
      cy - r * 0.85f,
      iconCx + r * 0.35f,
      cy + r * 0.35f,
      1.4f * density,
      1.4f * density,
      paint,
    )
    canvas.drawRoundRect(
      iconCx - r * 0.25f,
      cy - r * 0.25f,
      iconCx + r * 0.85f,
      cy + r * 0.85f,
      1.4f * density,
      1.4f * density,
      paint,
    )
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 10.5f * density
      typeface = android.graphics.Typeface.DEFAULT_BOLD
      textAlign = Paint.Align.CENTER
    }
    val fm = textPaint.fontMetrics
    val baseline = cy - (fm.ascent + fm.descent) / 2f
    canvas.drawText(stackCount.toString(), cx + 7f * density, baseline, textPaint)
  }

  /** 12.7：最多 7 个指示点，当前点 9×3dp 白 78%，其余 3×3dp 白 30%，距底边约 6dp。 */
  private fun drawStackIndicatorDots(canvas: Canvas) {
    val total = stackCount.coerceAtLeast(2)
    val maxDots = 7
    val dotCount = minOf(total, maxDots)
    val activeDot = if (total <= maxDots) {
      stackActiveIndex.coerceIn(0, dotCount - 1)
    } else {
      ((stackActiveIndex.toFloat() / (total - 1).coerceAtLeast(1)) * (dotCount - 1))
        .roundToInt()
        .coerceIn(0, dotCount - 1)
    }
    val activeW = 9f * density
    val inactiveW = 3f * density
    val h = 3f * density
    val gap = 3f * density
    val totalW = activeW + (dotCount - 1) * inactiveW + (dotCount - 1) * gap
    var x = (width - totalW) / 2f
    val bottom = height - 4.5f * density
    val top = bottom - h
    val r = h / 2f
    for (i in 0 until dotCount) {
      val isActive = i == activeDot
      val w = if (isActive) activeW else inactiveW
      val paint = if (isActive) stackActiveDotPaint else stackInactiveDotPaint
      canvas.drawRoundRect(x, top, x + w, bottom, r, r, paint)
      x += w + gap
    }
  }

  private fun drawGearIcon(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      style = Paint.Style.STROKE
      strokeWidth = 1.2f * density
      strokeCap = Paint.Cap.ROUND
    }
    val toothCount = 8
    val outerR = radius
    val innerR = radius * 0.72f
    val holeR = radius * 0.32f
    val path = Path()
    for (i in 0 until toothCount) {
      val angle = Math.PI * 2 * i / toothCount
      val next = Math.PI * 2 * (i + 0.5) / toothCount
      val x1 = cx + cos(angle).toFloat() * outerR
      val y1 = cy + sin(angle).toFloat() * outerR
      val x2 = cx + cos(next).toFloat() * innerR
      val y2 = cy + sin(next).toFloat() * innerR
      if (i == 0) path.moveTo(x1, y1) else path.lineTo(x1, y1)
      path.lineTo(x2, y2)
    }
    path.close()
    canvas.drawPath(path, paint)
    canvas.drawCircle(cx, cy, holeR, paint)
  }

  private inner class ResizeTouchListener : OnTouchListener {
    private var startSpanX = item.spanX
    private var startSpanY = item.spanY
    private var startWidthPx = 0
    private var startHeightPx = 0
    private var startRawX = 0f
    private var startRawY = 0f
    private var gridStepPx = 0
    private var previewSpanX = item.spanX
    private var previewSpanY = item.spanY

    @SuppressLint("ClickableViewAccessibility") // Resize drag gesture; not a click
    override fun onTouch(v: View, event: MotionEvent): Boolean {
      if (!editModeEnabled) return false
      val parent = parent as? WidgetCanvasLayout ?: return false
      gridStepPx = parent.gridStepPx
      val step = gridStepPx.coerceAtLeast(1)
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          resizeSnapAnimator?.cancel()
          resizeSnapAnimator = null
          startSpanX = item.spanX
          startSpanY = item.spanY
          previewSpanX = startSpanX
          previewSpanY = startSpanY
          startWidthPx = startSpanX * step
          startHeightPx = startSpanY * step
          startRawX = event.rawX
          startRawY = event.rawY
          scalableFrame.resetHostSizeCache()
          applyResizePreview(startSpanX, startSpanY, startWidthPx, startHeightPx)
          onInteractionActiveChange?.invoke(true)
          requestDisallowInterceptAllParents(true)
          return true
        }
        MotionEvent.ACTION_MOVE -> {
          val rawDy = event.rawY - startRawY
          val maxSpanX = parent.pageColumnCount - item.x
          val maxSpanY = (parent.pageRowCount - item.y).coerceAtLeast(1)
          val maxW = maxSpanX * step
          val maxH = maxSpanY * step
          val rawDx = event.rawX - startRawX
          val newW = (startWidthPx + rawDx).roundToInt().coerceIn(step, maxW)
          val newH = (startHeightPx + rawDy).roundToInt().coerceIn(step, maxH)
          val candidateSpanX = ((newW + step - 1) / step).coerceIn(1, maxSpanX)
          val candidateSpanY = ((newH + step - 1) / step).coerceIn(1, maxSpanY)
          val page = parent.currentPage ?: return true
          if (WidgetPanelGridLogic.isAreaFree(
              page = page,
              x = item.x,
              y = item.y,
              spanX = candidateSpanX,
              spanY = candidateSpanY,
              ignoreWidgetId = item.appWidgetId,
              ignoreStackId = item.stackId.takeIf { it.isNotBlank() },
            )
          ) {
            previewSpanX = candidateSpanX
            previewSpanY = candidateSpanY
            applyResizePreview(candidateSpanX, candidateSpanY, newW, newH)
          }
          return true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          requestDisallowInterceptAllParents(false)
          val newSpanX = previewSpanX
          val newSpanY = previewSpanY
          val sizeChanged = newSpanX != item.spanX || newSpanY != item.spanY
          finishResize(newSpanX, newSpanY, sizeChanged)
          onInteractionActiveChange?.invoke(false)
          return true
        }
      }
      return false
    }
  }

  private class ResizeHandleView(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val circleRadiusPx = 9f * density // 18dp 可见圆
    private val iconBoxPx = 10f * density     // 圆内 10dp 自绘 L 角标
    private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xCCFFFFFF.toInt() // 白色 80%
      style = Paint.Style.FILL
    }
    private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0x99000000.toInt() // 黑色 60%
      strokeWidth = 1.5f * density
      style = Paint.Style.STROKE
      strokeCap = Paint.Cap.ROUND
      strokeJoin = Paint.Join.ROUND
    }

    init {
      setWillNotDraw(false)
    }

    override fun onDraw(canvas: Canvas) {
      super.onDraw(canvas)
      val cx = width / 2f
      val cy = height / 2f
      canvas.drawCircle(cx, cy, circleRadiusPx, circlePaint)
      val left = cx - iconBoxPx / 2f
      val top = cy - iconBoxPx / 2f
      val x0 = left + iconBoxPx * 0.2f
      val y0 = top + iconBoxPx * 0.2f
      val x1 = left + iconBoxPx * 0.8f
      val y1 = top + iconBoxPx * 0.8f
      canvas.drawLine(x0, y1, x1, y1, cornerPaint)
      canvas.drawLine(x1, y0, x1, y1, cornerPaint)
    }
  }
}
