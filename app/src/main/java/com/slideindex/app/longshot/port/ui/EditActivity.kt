package com.slideindex.app.longshot.port.ui

/**
 * Portions derived from ScreenShot Dachshund
 * (https://github.com/aiya000/Android-ScreenShot-Dachshund), MIT License,
 * Copyright (c) 2026 aiya000. Modified for com.slideindex.app.
 */

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.slideindex.app.R
import com.slideindex.app.di.AppDependencies
import com.slideindex.app.longshot.port.join.Adjusting
import com.slideindex.app.longshot.port.join.CutModel
import com.slideindex.app.longshot.port.join.PreviewLayout
import com.slideindex.app.longshot.port.join.moveLowerEdge
import com.slideindex.app.longshot.port.join.moveUpperEdge
import com.slideindex.app.longshot.port.join.rejoinSeam
import com.slideindex.app.longshot.port.join.removeCut
import com.slideindex.app.longshot.port.join.unsavedWork
import com.slideindex.app.longshot.port.storage.CaptureFiles
import com.slideindex.app.longshot.port.storage.SavedImages
import com.slideindex.app.ui.compose.LocalAppDependencies
import com.slideindex.app.ui.miuix.MiuixConfirmDialog
import com.slideindex.app.ui.miuix.MiuixContentScaffold
import com.slideindex.app.ui.miuix.MiuixTopBarIconButton
import com.slideindex.app.ui.miuix.MiuixTopLayerRoot
import com.slideindex.app.ui.miuix.theme.ModuleTheme
import com.slideindex.app.util.AppLocaleApplier
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlin.concurrent.thread
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * The edit screen: the joined capture, with its seams to adjust, and a button to save it into
 * the shared pictures.
 *
 * The capture is kept as pages and cuts, not as one picture, so a seam can be moved and the
 * result drawn again at once; the joined PNG is only written when the user saves.
 *
 * This page is a standalone Activity launched by the accessibility service, so it owns its
 * window and theme (see `docs/add-flow-activity-migration.md`). The seam editor is an
 * in-page state of this Activity rather than a second navigation destination: the in-memory
 * capture and the unsaved cuts would have to be carried across a second host. Back still
 * walks adjust -> preview -> leave, so the user-visible hierarchy is preserved; making it a
 * real page stack is tracked as a separate follow-up.
 */
@AndroidEntryPoint
class EditActivity : ComponentActivity() {

    @Inject lateinit var deps: AppDependencies

    private sealed interface State {
        data object Loading : State

        data class Ready(
            val capture: LoadedCapture,
            val model: CutModel,
            /** The seam, or end of the image, being adjusted, or null. */
            val adjusting: Adjusting?,
            /** The cut whose page the user is being asked whether to delete, or null. */
            val deleting: Int?,
            val saving: Boolean,
            /** The cuts as they were at the last save, or null before any; what "unsaved" is measured against. */
            val savedModel: CutModel?,
            /** Whether the user is being asked whether to leave with unsaved work. */
            val leaving: Boolean,
        ) : State

        data class Failed(val message: String) : State
    }

    private var state by mutableStateOf<State>(State.Loading)
    private lateinit var files: CaptureFiles

    /**
     * Android 12/12L 上应用内语言只覆盖 `AppCompatActivity`，本页是普通
     * `ComponentActivity`；显式包一层，避免设置页切了语言而这一页仍跟随系统。
     */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleApplier.wrapContextIfNeeded(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val dir = intent.getStringExtra(EXTRA_DIR)
        if (dir == null) {
            finish()
            return
        }

        setContent {
            // 首帧就按用户主题画，避免先闪一下默认主题（见 add-flow-activity-migration §6）。
            var appSettings by remember { mutableStateOf(deps.settingsRepository.readSnapshot()) }
            LaunchedEffect(Unit) {
                appSettings = deps.settingsRepository.settings.first()
            }
            MiuixTopLayerRoot {
                CompositionLocalProvider(LocalAppDependencies provides deps) {
                    ModuleTheme(settings = appSettings) {
                        EditScreen(
                            state = state,
                            onSave = ::save,
                            onAdjust = { target -> update { it.copy(adjusting = target) } },
                            onAdjustDone = { update { it.copy(adjusting = null) } },
                            onMoveUpperEdge = { target, rows -> update { it.copy(model = it.model.moveUpperEdge(target, rows)) } },
                            onMoveLowerEdge = { target, rows -> update { it.copy(model = it.model.moveLowerEdge(target, rows)) } },
                            onDelete = { cut -> update { it.copy(deleting = cut) } },
                            onDeleteCancelled = { update { it.copy(deleting = null) } },
                            onDeleteConfirmed = ::deleteConfirmed,
                            onLeave = { update { it.copy(leaving = true) } },
                            onLeaveCancelled = { update { it.copy(leaving = false) } },
                            onLeaveConfirmed = { finish() },
                        )
                    }
                }
            }
        }

        load(dir)
    }

    /**
     * A capture finished while this screen was still up: the service sends its folder
     * here rather than opening a second screen, and the new capture takes the old one's
     * place. Whatever was not saved of the old one is left behind in the cache.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val dir = intent.getStringExtra(EXTRA_DIR) ?: return
        setIntent(intent)
        load(dir)
    }

    override fun onDestroy() {
        if (::files.isInitialized) stopShowing(files)
        super.onDestroy()
    }

    /** Shows the capture in [dir]: a loading screen first, the edit screen once the pages are joined. */
    private fun load(dir: String) {
        val loading = CaptureFiles.open(dir)
        if (::files.isInitialized) stopShowing(files)
        files = loading
        synchronized(showing) { showing += loading.dir }
        state = State.Loading
        Log.d(TAG, "editing ${loading.dir.name}")
        thread(name = "load") {
            val result = runCatching { Joining.load(loading) }
            runOnUiThread {
                // Another capture may have taken over while this one was being joined
                if (files !== loading) return@runOnUiThread
                state = result.fold(
                    onSuccess = {
                        State.Ready(
                            it, it.model,
                            adjusting = null, deleting = null, saving = false,
                            savedModel = null, leaving = false,
                        )
                    },
                    onFailure = {
                        Log.w(TAG, "load failed", it)
                        State.Failed(getString(R.string.join_failed))
                    },
                )
            }
        }
    }

    /**
     * Drops the page the user confirmed. The two pages that become neighbours are joined
     * afresh from their own overlap, since the cut between them was worked out against the
     * page that is now gone.
     */
    private fun deleteConfirmed() {
        update { ready ->
            val index = ready.deleting ?: return@update ready
            if (ready.model.cuts.size < 2) return@update ready.copy(deleting = null)
            var model = ready.model.removeCut(index)
            if (index in 1 until model.cuts.size) {
                model = model.rejoinSeam(index - 1, ready.capture.pages, ready.capture.edges)
            }
            ready.copy(model = model, deleting = null)
        }
    }

    private fun update(change: (State.Ready) -> State.Ready) {
        val ready = state as? State.Ready ?: return
        state = change(ready)
    }

    private fun save() {
        val ready = state as? State.Ready ?: return
        if (ready.saving) return
        state = ready.copy(saving = true)
        val model = ready.model
        thread(name = "save") {
            val name = runCatching { Joining.write(files, ready.capture.pages, model) }
                .onFailure { Log.w(TAG, "join failed", it) }
                .getOrNull()
                ?.let { SavedImages.save(this, it) }
            runOnUiThread {
                update {
                    it.copy(
                        saving = false,
                        savedModel = if (name != null) model else it.savedModel,
                    )
                }
                Toast.makeText(
                    this,
                    if (name == null) getString(R.string.save_failed) else getString(R.string.saved_to, name),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    private fun EditScreen(
        state: State,
        onSave: () -> Unit,
        onAdjust: (Adjusting) -> Unit,
        onAdjustDone: () -> Unit,
        onMoveUpperEdge: (Adjusting, Int) -> Unit,
        onMoveLowerEdge: (Adjusting, Int) -> Unit,
        onDelete: (Int) -> Unit,
        onDeleteCancelled: () -> Unit,
        onDeleteConfirmed: () -> Unit,
        onLeave: () -> Unit,
        onLeaveCancelled: () -> Unit,
        onLeaveConfirmed: () -> Unit,
    ) {
        // Back closes the adjust screen when one is open, and otherwise leaves the capture
        // -- after asking, when leaving would lose what has not been saved
        val ready = state as? State.Ready
        BackHandler(enabled = ready != null && (ready.adjusting != null || unsavedWork(ready.savedModel, ready.model))) {
            if (ready?.adjusting != null) onAdjustDone() else onLeave()
        }
        if (state is State.Ready && state.adjusting != null) {
            val target = state.adjusting
            AdjustSeamScreen(
                capture = state.capture,
                model = state.model,
                adjusting = target,
                onMoveUpperEdge = { rows -> onMoveUpperEdge(target, rows) },
                onMoveLowerEdge = { rows -> onMoveLowerEdge(target, rows) },
                onDone = onAdjustDone,
            )
            return
        }
        MiuixContentScaffold(
            // testTagsAsResourceId: the device tests reach the controls by these tags
            modifier = Modifier.semantics { testTagsAsResourceId = true },
            title = stringResource(R.string.edit_title),
            onBack = {
                if (ready != null && unsavedWork(ready.savedModel, ready.model)) onLeave() else onLeaveConfirmed()
            },
            actions = {
                val savingLabel = stringResource(R.string.saving)
                if (ready != null) {
                    MiuixTopBarIconButton(
                        onClick = onSave,
                        enabled = !ready.saving,
                        modifier = Modifier.testTag("save"),
                    ) {
                        if (ready.saving) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .size(20.dp)
                                    .semantics { contentDescription = savingLabel },
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = MiuixIcons.Medium.Ok,
                                contentDescription = stringResource(R.string.save),
                                tint = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            },
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                when (state) {
                    State.Loading -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.joining),
                            style = MiuixTheme.textStyles.body1,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                    }

                    is State.Failed -> Text(
                        text = state.message,
                        style = MiuixTheme.textStyles.body1,
                        modifier = Modifier.padding(24.dp),
                    )

                    is State.Ready -> {
                        JoinedPreview(
                            capture = state.capture,
                            model = state.model,
                            onAdjust = onAdjust,
                            onDelete = onDelete,
                            canDelete = state.model.cuts.size > 1,
                        )
                        DeletePageDialog(
                            pageNumber = state.deleting,
                            onCancel = onDeleteCancelled,
                            onConfirm = onDeleteConfirmed,
                        )
                        LeaveDialog(
                            show = state.leaving,
                            onCancel = onLeaveCancelled,
                            onConfirm = onLeaveConfirmed,
                        )
                    }
                }
            }
        }
    }

    /**
     * The joined image exactly as it will be saved -- the cuts stacked with nothing between
     * them -- and, beside it, an Adjust button level with each seam, a Delete button level
     * with each page, and at the very top and the very bottom a button to trim where the
     * image starts and where it ends. A thin line across the image marks each seam.
     */
    @Composable
    private fun JoinedPreview(
        capture: LoadedCapture,
        model: CutModel,
        onAdjust: (Adjusting) -> Unit,
        onDelete: (Int) -> Unit,
        canDelete: Boolean,
    ) {
        val density = LocalDensity.current
        val controlsWidth = 104.dp
        val buttonHeight = 40.dp
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .testTag("joined"),
        ) {
            val imageWidth = maxWidth - controlsWidth
            val previewWidth = capture.previews.first().width
            val scale = with(density) { imageWidth.toPx() } / previewWidth
            val layout = PreviewLayout.of(model, capture.sample, scale)
            val totalHeight = with(density) { layout.totalHeight.toDp() }
            val buttonHeightPx = with(density) { buttonHeight.roundToPx() }
            val seamColor = MiuixTheme.colorScheme.primary
            // The side buttons are small (104 x 40dp); a smaller text style keeps the
            // longer translations on one line and inside the 40dp button.
            val sideTextStyle = MiuixTheme.textStyles.footnote1
            val sideInsideMargin = PaddingValues(horizontal = 6.dp, vertical = 4.dp)

            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .width(imageWidth)
                        .height(totalHeight),
                ) {
                    for (segment in layout.segments) {
                        if (segment.previewRows <= 0) continue
                        val preview = capture.previews[model.cuts[segment.cutIndex].pageIndex]
                        Image(
                            painter = BitmapPainter(
                                preview.asImageBitmap(),
                                srcOffset = IntOffset(0, segment.previewTop),
                                srcSize = IntSize(preview.width, segment.previewRows),
                            ),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .offset { IntOffset(0, segment.top) }
                                .width(imageWidth)
                                .height(with(density) { segment.height.toDp() }),
                        )
                    }
                    Canvas(modifier = Modifier.matchParentSize()) {
                        // a hairline: the seam is marked, not covered
                        for (y in layout.seamTops) {
                            drawLine(
                                color = seamColor,
                                start = Offset(0f, y.toFloat()),
                                end = Offset(size.width, y.toFloat()),
                                strokeWidth = 1f,
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .width(controlsWidth)
                        .height(totalHeight),
                ) {
                    if (canDelete) {
                        for (segment in layout.segments) {
                            val y = (segment.centre - buttonHeightPx / 2).coerceIn(0, maxOf(0, layout.totalHeight - buttonHeightPx))
                            TextButton(
                                text = stringResource(R.string.delete_page),
                                onClick = { onDelete(segment.cutIndex) },
                                modifier = Modifier
                                    .offset { IntOffset(0, y) }
                                    .width(controlsWidth)
                                    .height(buttonHeight)
                                    .testTag("delete-${segment.cutIndex}"),
                                minHeight = buttonHeight,
                                cornerRadius = 12.dp,
                                insideMargin = sideInsideMargin,
                            )
                        }
                    }
                    layout.seamTops.forEachIndexed { seam, seamTop ->
                        val y = (seamTop - buttonHeightPx / 2).coerceIn(0, maxOf(0, layout.totalHeight - buttonHeightPx))
                        TextButton(
                            text = stringResource(R.string.adjust_seam),
                            onClick = { onAdjust(Adjusting.Seam(seam)) },
                            modifier = Modifier
                                .offset { IntOffset(0, y) }
                                .width(controlsWidth)
                                .height(buttonHeight)
                                .testTag("adjust-$seam"),
                            minHeight = buttonHeight,
                            cornerRadius = 12.dp,
                            insideMargin = sideInsideMargin,
                        )
                    }
                    // The ends of the image: level with its top and with its bottom. Their
                    // labels are two words, so the button's own padding is tightened to fit them
                    Button(
                        onClick = { onAdjust(Adjusting.Start) },
                        modifier = Modifier
                            .width(controlsWidth)
                            .height(buttonHeight)
                            .testTag("trim-start"),
                        minHeight = buttonHeight,
                        cornerRadius = 12.dp,
                        insideMargin = sideInsideMargin,
                        colors = ButtonDefaults.buttonColors(),
                    ) {
                        Text(
                            text = stringResource(R.string.trim_start),
                            style = sideTextStyle,
                            maxLines = 1,
                        )
                    }
                    Button(
                        onClick = { onAdjust(Adjusting.End) },
                        modifier = Modifier
                            .offset { IntOffset(0, maxOf(0, layout.totalHeight - buttonHeightPx)) }
                            .width(controlsWidth)
                            .height(buttonHeight)
                            .testTag("trim-end"),
                        minHeight = buttonHeight,
                        cornerRadius = 12.dp,
                        insideMargin = sideInsideMargin,
                        colors = ButtonDefaults.buttonColors(),
                    ) {
                        Text(
                            text = stringResource(R.string.trim_end),
                            style = sideTextStyle,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    /** The question before a page goes: nothing happens until the user says yes. */
    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    private fun DeletePageDialog(pageNumber: Int?, onCancel: () -> Unit, onConfirm: () -> Unit) {
        MiuixConfirmDialog(
            show = pageNumber != null,
            onDismissRequest = onCancel,
            title = if (pageNumber != null) stringResource(R.string.delete_title, pageNumber + 1) else "",
            message = stringResource(R.string.delete_message),
            confirmText = stringResource(R.string.delete_confirm),
            onConfirm = onConfirm,
            dismissText = stringResource(R.string.cancel),
            contentModifier = Modifier.semantics { testTagsAsResourceId = true },
            confirmTestTag = "delete-confirm",
            dismissTestTag = "delete-cancel",
        )
    }

    /** The question before unsaved work is left behind: only Leave closes the screen. */
    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    private fun LeaveDialog(show: Boolean, onCancel: () -> Unit, onConfirm: () -> Unit) {
        MiuixConfirmDialog(
            show = show,
            onDismissRequest = onCancel,
            title = stringResource(R.string.leave_title),
            message = stringResource(R.string.leave_message),
            confirmText = stringResource(R.string.leave_confirm),
            onConfirm = onConfirm,
            dismissText = stringResource(R.string.cancel),
            contentModifier = Modifier.semantics { testTagsAsResourceId = true },
            confirmTestTag = "leave-confirm",
            dismissTestTag = "leave-cancel",
        )
    }

    private fun stopShowing(files: CaptureFiles) {
        synchronized(showing) { showing -= files.dir }
    }

    companion object {
        private const val TAG = "Dachshund"
        private const val EXTRA_DIR = "dir"

        /**
         * The capture folders edit screens are showing right now. A capture that starts
         * sweeps the other folders from the cache; these have to stay, since their Save
         * still reads them.
         */
        private val showing = mutableSetOf<java.io.File>()

        /** The capture folders an edit screen still shows, for the sweep to leave alone. */
        fun foldersBeingEdited(): List<java.io.File> = synchronized(showing) { showing.toList() }

        fun intent(context: Context, files: CaptureFiles): Intent =
            Intent(context, EditActivity::class.java).putExtra(EXTRA_DIR, files.dir.path)
    }
}
