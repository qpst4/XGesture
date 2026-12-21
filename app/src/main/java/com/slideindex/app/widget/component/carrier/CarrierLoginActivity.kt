package com.slideindex.app.widget.component.carrier

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.Settings
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt
import com.slideindex.app.R
import com.slideindex.app.ui.miuix.MiuixGlassBackNavigationIcon
import com.slideindex.app.ui.miuix.MiuixListScaffold
import com.slideindex.app.ui.miuix.groupedCardItems
import com.slideindex.app.ui.settings.components.LazySettingsItem
import com.slideindex.app.ui.settings.components.settingsCardScopeItem
import com.slideindex.app.ui.settings.components.settingsLazySmallTitle
import com.slideindex.app.ui.settings.components.settingsLazyTipCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.UUID

/**
 * 三网运营商账号统一登录页（Miuix 风格）。
 *
 * - 中国联通：输入手机号后打开官方 H5 登录页，完成滑块与短信验证，读取 Cookie / `token_online` / `desmobile`。
 * - 中国电信：纯 HTTP（手机号 + 6 位服务密码），本机 Keystore 加密保存。
 * - 中国移动：内嵌官方 H5 WebView（`wx.10086.cn`），注入 fetch/XHR 拦截器捕获
 *   `getNewMarginInfo` / `getMainPlan` / `fareBalance` 等返回数据。
 */
class CarrierLoginActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialCarrier = CarrierType.fromId(intent.getStringExtra(EXTRA_CARRIER_TYPE))
        setContent {
            MiuixTheme {
                CarrierLoginScreen(
                    initialCarrier = initialCarrier,
                    onBack = { finish() },
                    onSuccess = {
                        setResult(RESULT_OK)
                        finish()
                    },
                )
            }
        }
    }

    companion object {
        private const val EXTRA_CARRIER_TYPE = "carrier_type"

        fun launch(context: Context, carrierType: CarrierType = CarrierType.UNICOM) {
            val intent = Intent(context, CarrierLoginActivity::class.java).apply {
                putExtra(EXTRA_CARRIER_TYPE, carrierType.id)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}

@Composable
private fun CarrierLoginScreen(
    initialCarrier: CarrierType,
    onBack: () -> Unit,
    onSuccess: () -> Unit,
) {
    var selected by remember { mutableStateOf(initialCarrier) }
    val title = when (selected) {
        CarrierType.UNICOM -> stringResource(R.string.carrier_login_unicom_title)
        CarrierType.TELECOM -> stringResource(R.string.carrier_login_telecom_title)
        CarrierType.MOBILE -> stringResource(R.string.carrier_login_mobile_title)
    }

    MiuixListScaffold(
        title = title,
        modifier = Modifier.fillMaxSize(),
        navigationIcon = { MiuixGlassBackNavigationIcon(onBack) },
    ) {
        LazySettingsItem(key = "carrier-tab-bar") {
            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                MiuixCarrierTabBar(
                    selected = selected,
                    onSelect = { selected = it },
                )
            }
        }
        when (selected) {
            CarrierType.UNICOM -> unicomLoginItems(onSuccess = onSuccess)
            CarrierType.TELECOM -> telecomLoginItems(onSuccess = onSuccess)
            CarrierType.MOBILE -> mobileLoginItems(onSuccess = onSuccess)
        }
    }
}

@Composable
private fun MiuixCarrierTabBar(
    selected: CarrierType,
    onSelect: (CarrierType) -> Unit,
) {
    val bg = MiuixTheme.colorScheme.surfaceContainerHigh
    val activeBg = MiuixTheme.colorScheme.surface
    val activeColor = MiuixTheme.colorScheme.primary
    val inactiveColor = MiuixTheme.colorScheme.onSurfaceVariantSummary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CarrierType.entries.forEach { carrier ->
            val isSelected = carrier == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (isSelected) activeBg else Color.Transparent)
                    .clickable { onSelect(carrier) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = carrier.displayName,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) activeColor else inactiveColor,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.telecomLoginItems(
    onSuccess: () -> Unit,
) {
    settingsLazySmallTitle(
        key = "telecom-account-title",
        title = "中国电信账号",
    )
    item(key = "telecom-form") {
        TelecomLoginCard(onSuccess = onSuccess)
    }
    settingsLazyTipCard(
        key = "telecom-tip",
        text = "服务密码仅保存在本机 Keystore 加密存储，用于登录中国电信官方接口查询用量。",
    )
}

@Composable
private fun TelecomLoginCard(onSuccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var useSmsMode by remember { mutableStateOf(true) }
    var phone by remember { mutableStateOf("") }
    var smsCode by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("填入电信手机号，点「获取验证码」") }

    var smsSession by remember { mutableStateOf<TelecomSmsSession?>(null) }
    var sliderChallenge by remember { mutableStateOf<TelecomSliderChallenge?>(null) }
    var smsSent by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 短信验证 / 服务密码 双模式切换
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            listOf(true to "短信验证码（推荐）", false to "服务密码").forEach { (isSms, text) ->
                val selected = useSmsMode == isSms
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) MiuixTheme.colorScheme.surface else Color.Transparent)
                        .clickable {
                            useSmsMode = isSms
                            status = if (isSms) {
                                "填入电信手机号，点「获取验证码」"
                            } else {
                                "填入电信手机号与 6 位服务密码"
                            }
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = text,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        TextField(
            value = phone,
            onValueChange = { phone = it.filter { c -> c.isDigit() }.take(11) },
            label = stringResource(R.string.carrier_login_phone_hint),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        if (useSmsMode) {
            TextButton(
                text = if (busy) "正在加载…" else if (smsSent) "重新获取验证码" else "获取验证码",
                onClick = {
                    if (busy) return@TextButton
                    busy = true
                    status = "正在拉取电信滑块验证…"
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            TelecomClient.prepareSliderChallenge(phone)
                        }
                        res.onSuccess { (session, challenge) ->
                            smsSession = session
                            sliderChallenge = challenge
                            smsSent = false
                            status = "请拖动下方滑块完成验证，通过后自动发送短信"
                        }.onFailure { err ->
                            status = err.message ?: "获取滑块失败"
                        }
                        busy = false
                    }
                },
                enabled = !busy && phone.length == 11,
                colors = ButtonDefaults.textButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
            )

            sliderChallenge?.let { challenge ->
                ManualSliderCaptchaBox(
                    challenge = challenge,
                    enabled = !busy,
                    onSubmit = { ratio, startMs, endMs ->
                        val session = smsSession ?: return@ManualSliderCaptchaBox
                        busy = true
                        status = "正在校验滑块并发送短信…"
                        scope.launch {
                            val verifyRes = withContext(Dispatchers.IO) {
                                TelecomClient.verifySliderAndSendSms(session, challenge, ratio, startMs, endMs)
                            }
                            verifyRes.onSuccess { updatedSession ->
                                smsSession = updatedSession
                                sliderChallenge = null
                                smsSent = true
                                status = "短信验证码已发送，请查收并填写"
                            }.onFailure { err ->
                                status = err.message ?: "滑块校验失败，请重新拖动"
                                val retry = withContext(Dispatchers.IO) {
                                    TelecomClient.prepareSliderChallenge(phone)
                                }
                                retry.onSuccess { (newSess, newCh) ->
                                    smsSession = newSess
                                    sliderChallenge = newCh
                                }
                            }
                            busy = false
                        }
                    },
                )
            }

            if (smsSent) {
                TextField(
                    value = smsCode,
                    onValueChange = { smsCode = it.filter { c -> c.isDigit() }.take(6) },
                    label = "短信验证码",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    text = if (busy) "正在登录…" else stringResource(R.string.carrier_login_save_btn),
                    onClick = {
                        val session = smsSession ?: return@TextButton
                        if (busy) return@TextButton
                        busy = true
                        status = "正在登录中国电信…"
                        scope.launch {
                            val loginRes = withContext(Dispatchers.IO) {
                                TelecomClient.loginWithSms(session, smsCode)
                            }
                            loginRes.onSuccess { account ->
                                val nextLabel = "卡${CarrierCredentialStore.loadAccounts(context).size + 1}"
                                val savedAccount = account.copy(label = nextLabel)
                                if (!CarrierCredentialStore.upsertAccount(context, savedAccount)) {
                                    status = "保存失败：本机加密存储不可用"
                                    Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
                                } else {
                                    val refreshRes = withContext(Dispatchers.IO) {
                                        CarrierCacheRepository.refresh(context, savedAccount)
                                    }
                                    val tip = when (refreshRes) {
                                        is CarrierRefreshResult.Success -> "电信账号已保存并获取数据"
                                        is CarrierRefreshResult.AuthExpired -> "电信已保存，但查询鉴权失败：${refreshRes.message}"
                                        is CarrierRefreshResult.Failure -> "电信已保存，但查询失败：${refreshRes.message}"
                                        is CarrierRefreshResult.CachedFallback -> "电信账号已保存"
                                    }
                                    Toast.makeText(context, tip, Toast.LENGTH_LONG).show()
                                    onSuccess()
                                }
                            }.onFailure { err ->
                                status = err.message ?: "短信登录失败"
                            }
                            busy = false
                        }
                    },
                    enabled = !busy && smsCode.length >= 4,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                )
            }
        } else {
            TextField(
                value = password,
                onValueChange = { password = it.filter { c -> c.isDigit() }.take(8) },
                label = stringResource(R.string.carrier_login_service_pwd_hint),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                text = if (busy) "正在登录…" else stringResource(R.string.carrier_login_save_btn),
                onClick = {
                    if (busy) return@TextButton
                    busy = true
                    status = "正在登录中国电信…"
                    val androidId = runCatching {
                        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
                    }.getOrNull().orEmpty()
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            TelecomClient.login(phone, password, androidId)
                        }
                        result.onSuccess { account ->
                            val nextLabel = "卡${CarrierCredentialStore.loadAccounts(context).size + 1}"
                            val savedAccount = account.copy(label = nextLabel)
                            val savedOk = CarrierCredentialStore.upsertAccount(context, savedAccount)
                            if (!savedOk) {
                                status = "保存失败：本机加密存储不可用"
                                Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
                            } else {
                                val refreshRes = withContext(Dispatchers.IO) {
                                    CarrierCacheRepository.refresh(context, savedAccount)
                                }
                                val tip = when (refreshRes) {
                                    is CarrierRefreshResult.Success -> "电信账号已保存并获取数据"
                                    is CarrierRefreshResult.AuthExpired -> "电信已保存，但查询鉴权失败：${refreshRes.message}"
                                    is CarrierRefreshResult.Failure -> "电信已保存，但查询失败：${refreshRes.message}"
                                    is CarrierRefreshResult.CachedFallback -> "电信账号已保存"
                                }
                                Toast.makeText(context, tip, Toast.LENGTH_LONG).show()
                                onSuccess()
                            }
                        }.onFailure { err ->
                            status = err.message ?: "登录失败，请检查手机号与服务密码"
                        }
                        busy = false
                    }
                },
                enabled = !busy && phone.length == 11 && password.length >= 6,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            )
        }

        Text(
            text = "当前状态：$status",
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun ManualSliderCaptchaBox(
    challenge: TelecomSliderChallenge,
    enabled: Boolean,
    onSubmit: (ratio: Float, startMs: Long, endMs: Long) -> Unit,
) {
    var ratio by remember(challenge.key) { mutableFloatStateOf(0f) }
    var dragStartMs by remember(challenge.key) { mutableLongStateOf(0L) }
    val bgRatio = remember(challenge.key) {
        (challenge.bgBitmap.width.toFloat() / challenge.bgBitmap.height.coerceAtLeast(1)).coerceIn(1.2f, 3.2f)
    }
    val pieceWidthFraction = remember(challenge.key) {
        (challenge.pieceBitmap.width.toFloat() / challenge.bgBitmap.width.coerceAtLeast(1)).coerceIn(0.08f, 0.35f)
    }
    val density = LocalDensity.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(bgRatio)
                .clip(RoundedCornerShape(8.dp)),
        ) {
            val containerW = constraints.maxWidth.toFloat()
            val pieceW = containerW * pieceWidthFraction
            val maxOffsetPx = (containerW - pieceW).coerceAtLeast(1f)

            Image(
                bitmap = challenge.bgBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
            Image(
                bitmap = challenge.pieceBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillHeight,
                modifier = Modifier
                    .fillMaxHeight()
                    .width(with(density) { pieceW.toDp() })
                    .offset { IntOffset((ratio * maxOffsetPx).roundToInt(), 0) },
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(RoundedCornerShape(19.dp))
                .background(MiuixTheme.colorScheme.surface)
                .pointerInput(challenge.key, enabled) {
                    if (!enabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { dragStartMs = System.currentTimeMillis() },
                        onHorizontalDrag = { _, dragAmount ->
                            val track = (size.width - 48.dp.toPx()).coerceAtLeast(1f)
                            ratio = (ratio + dragAmount / track).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val endMs = System.currentTimeMillis()
                            val startMs = if (dragStartMs > 0L) dragStartMs else endMs - 600L
                            onSubmit(ratio, startMs, endMs)
                        },
                        onDragCancel = { ratio = 0f },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            val thumbSize = 34.dp
            val maxThumbPx = with(density) { (maxWidth - thumbSize - 4.dp).toPx() }.coerceAtLeast(1f)
            Text(
                text = "向右拖动滑块对齐缺口",
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 2.dp)
                    .offset { IntOffset((ratio * maxThumbPx).roundToInt(), 0) }
                    .size(thumbSize)
                    .clip(RoundedCornerShape(17.dp))
                    .background(MiuixTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text("→", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.unicomLoginItems(
    onSuccess: () -> Unit,
) {
    settingsLazySmallTitle(
        key = "unicom-account-title",
        title = "中国联通账号",
    )
    item(key = "unicom-form") {
        UnicomLoginCard(onSuccess = onSuccess)
    }
    settingsLazyTipCard(
        key = "unicom-tip",
        text = "滑块与短信验证由联通官方页面完成，本应用只接收验证结果并加密保存登录态。",
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun UnicomLoginCard(onSuccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phone by remember { mutableStateOf("") }
    var smsCode by remember { mutableStateOf("") }
    var session by remember { mutableStateOf<UnicomLoginSession?>(null) }
    var showCaptcha by remember { mutableStateOf(false) }
    var smsSent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("填入联通手机号，点「获取验证码」") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose { webViewRef?.destroy() }
    }

    val captchaHtml = remember(session?.captchaAppId) {
        val appId = session?.captchaAppId ?: UnicomClient.TCAPTCHA_APPID
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
          <script src="https://turing.captcha.qcloud.com/TCaptcha.js"></script>
          <style>
            body { margin:0; display:flex; align-items:center; justify-content:center; height:100vh; font-family:sans-serif; background:#f6f7fb; color:#333; }
            button { padding:12px 24px; border:none; border-radius:12px; background:#2563eb; color:#fff; font-size:15px; }
          </style>
        </head>
        <body>
          <button onclick="openCap()">点击完成滑块验证</button>
          <script>
            function openCap() {
              try {
                var cap = new TencentCaptcha('$appId', function(res) {
                  if (res && res.ret === 0 && res.ticket) {
                    window.XGestureUnicom.onCaptchaResult(res.ticket, res.randstr || '');
                  } else {
                    window.XGestureUnicom.onCaptchaCancel();
                  }
                });
                cap.show();
              } catch (e) {
                window.XGestureUnicom.onCaptchaError(String(e));
              }
            }
            window.addEventListener('load', function() { setTimeout(openCap, 250); });
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TextField(
            value = phone,
            onValueChange = { phone = it.filter { c -> c.isDigit() }.take(11) },
            label = stringResource(R.string.carrier_login_phone_hint),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(
            text = if (busy) "正在准备…" else if (smsSent) "重新获取验证码" else "获取验证码",
            onClick = {
                if (busy) return@TextButton
                busy = true
                status = "正在初始化联通滑块验证…"
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        UnicomClient.prepareSmsSession(phone)
                    }
                    res.onSuccess { newSession ->
                        session = newSession
                        smsSent = false
                        showCaptcha = true
                        status = "请在下方完成官方滑块验证，通过后自动发送短信"
                    }.onFailure { err ->
                        status = err.message ?: "初始化联通验证失败"
                    }
                    busy = false
                }
            },
            enabled = !busy && phone.length == 11,
            colors = ButtonDefaults.textButtonColors(),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
        )

        if (showCaptcha && session != null) {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .clip(RoundedCornerShape(14.dp)),
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onCaptchaResult(ticket: String, randStr: String) {
                                    val cur = session ?: return
                                    scope.launch {
                                        showCaptcha = false
                                        busy = true
                                        status = "滑块通过，正在发送短信验证码…"
                                        val sendRes = withContext(Dispatchers.IO) {
                                            UnicomClient.submitCaptchaAndSendSms(cur, ticket, randStr)
                                        }
                                        sendRes.onSuccess { (updated, tip) ->
                                            session = updated
                                            smsSent = true
                                            status = tip
                                        }.onFailure { err ->
                                            status = err.message ?: "滑块校验或短信发送失败"
                                        }
                                        busy = false
                                    }
                                }

                                @JavascriptInterface
                                fun onCaptchaCancel() {
                                    scope.launch { status = "已取消滑块验证，可重新点击验证按钮" }
                                }

                                @JavascriptInterface
                                fun onCaptchaError(msg: String) {
                                    scope.launch { status = "滑块加载失败：$msg" }
                                }
                            },
                            "XGestureUnicom",
                        )
                        webViewClient = WebViewClient()
                        loadDataWithBaseURL(
                            UnicomClient.CAPTCHA_BASE_URL,
                            captchaHtml,
                            "text/html",
                            "UTF-8",
                            null,
                        )
                    }
                },
            )
        }

        if (smsSent) {
            TextField(
                value = smsCode,
                onValueChange = { smsCode = it.filter { c -> c.isDigit() }.take(6) },
                label = "短信验证码",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                text = if (busy) "正在登录…" else stringResource(R.string.carrier_login_save_btn),
                onClick = {
                    val cur = session ?: return@TextButton
                    if (busy) return@TextButton
                    busy = true
                    status = "正在登录中国联通…"
                    scope.launch {
                        val loginRes = withContext(Dispatchers.IO) {
                            UnicomClient.loginWithSms(cur, smsCode)
                        }
                        loginRes.onSuccess { account ->
                            val nextLabel = "卡${CarrierCredentialStore.loadAccounts(context).size + 1}"
                            val savedAccount = account.copy(label = nextLabel)
                            if (!CarrierCredentialStore.upsertAccount(context, savedAccount)) {
                                status = "保存失败：本机加密存储不可用"
                                Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
                            } else {
                                val refreshRes = withContext(Dispatchers.IO) {
                                    CarrierCacheRepository.refresh(context, savedAccount)
                                }
                                val tip = when (refreshRes) {
                                    is CarrierRefreshResult.Success -> "联通账号已保存并获取数据"
                                    is CarrierRefreshResult.AuthExpired -> "联通已保存，但查询鉴权失败：${refreshRes.message}"
                                    is CarrierRefreshResult.Failure -> "联通已保存，但查询失败：${refreshRes.message}"
                                    is CarrierRefreshResult.CachedFallback -> "联通账号已保存"
                                }
                                Toast.makeText(context, tip, Toast.LENGTH_LONG).show()
                                onSuccess()
                            }
                        }.onFailure { err ->
                            status = err.message ?: "联通短信登录失败"
                        }
                        busy = false
                    }
                },
                enabled = !busy && smsCode.length >= 4,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            )
        }

        Text(
            text = "当前状态：$status",
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.mobileLoginItems(
    onSuccess: () -> Unit,
) {
    settingsLazySmallTitle(
        key = "mobile-account-title",
        title = "中国移动账号",
    )
    item(key = "mobile-form") {
        MobileLoginCard(onSuccess = onSuccess)
    }
    settingsLazyTipCard(
        key = "mobile-tip",
        text = "登录在中国移动官方页面完成，本应用只读取页面已返回的用量数据。",
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MobileLoginCard(onSuccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var label by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("在中国移动官方页面完成登录，完成后点「已完成登录，立即读取」") }
    var capturedMainPlan by remember { mutableStateOf<String?>(null) }
    var capturedMargin by remember { mutableStateOf<String?>(null) }
    var capturedMarginUrl by remember { mutableStateOf("") }
    var capturedBalance by remember { mutableStateOf<String?>(null) }
    var capturedBalanceUrl by remember { mutableStateOf("") }
    var capturedNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var busy by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { webViewRef?.destroy() }
    }

    val hookScript = remember {
        """
        (function() {
          if (window.__xgCarrierHooked) return;
          window.__xgCarrierHooked = true;
          const targets = ['getNewMarginInfo','getMainPlan','fareBalance','accountFeeBalanceQuery','getCustBaseInfo'];
          function matchKind(url) {
            for (const t of targets) {
              if (url && url.indexOf(t) >= 0) return t;
            }
            return null;
          }
          const origFetch = window.fetch;
          if (origFetch) {
            window.fetch = async function(...args) {
              const resp = await origFetch.apply(this, args);
              try {
                const url = typeof args[0] === 'string' ? args[0] : (args[0] && args[0].url) || '';
                const kind = matchKind(url);
                if (kind) {
                  resp.clone().text().then(t => window.XGestureCarrier.onApiCaptured(kind, url, t));
                }
              } catch (e) {}
              return resp;
            };
          }
          const origOpen = XMLHttpRequest.prototype.open;
          XMLHttpRequest.prototype.open = function(method, url) {
            this.__xgUrl = url;
            return origOpen.apply(this, arguments);
          };
          const origSend = XMLHttpRequest.prototype.send;
          XMLHttpRequest.prototype.send = function() {
            const self = this;
            self.addEventListener('load', function() {
              try {
                const kind = matchKind(self.__xgUrl || '');
                if (kind && self.responseText) {
                  window.XGestureCarrier.onApiCaptured(kind, self.__xgUrl || '', self.responseText);
                }
              } catch (e) {}
            });
            return origSend.apply(this, arguments);
          };
        })();
        """.trimIndent()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TextField(
            value = label,
            onValueChange = { label = it.take(16) },
            label = stringResource(R.string.carrier_login_label_hint),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .height(430.dp)
                .clip(RoundedCornerShape(14.dp)),
            factory = { ctx ->
                WebView(ctx).apply {
                    webViewRef = this
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onApiCaptured(kind: String, url: String, payload: String) {
                                when (kind) {
                                    "getMainPlan" -> capturedMainPlan = payload
                                    "getNewMarginInfo" -> {
                                        capturedMargin = payload
                                        if (url.startsWith("http")) capturedMarginUrl = url
                                    }
                                    "fareBalance", "accountFeeBalanceQuery" -> {
                                        capturedBalance = payload
                                        if (url.startsWith("http")) capturedBalanceUrl = url
                                    }
                                }
                                if (kind !in capturedNames) {
                                    capturedNames = capturedNames + kind
                                }
                            }
                        },
                        "XGestureCarrier",
                    )
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            view?.evaluateJavascript(hookScript, null)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            view?.evaluateJavascript(hookScript, null)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean = false
                    }
                    loadUrl(MobileClient.LOGIN_URL)
                }
            },
        )
        TextButton(
            text = if (busy) "正在读取…" else stringResource(R.string.carrier_login_read_btn),
            onClick = {
                if (busy) return@TextButton
                val wv = webViewRef
                val cookies = CookieManager.getInstance().getCookie("https://wx.10086.cn").orEmpty()
                if (cookies.isBlank()) {
                    status = "暂未读取到登录 Cookie，请先完成验证码登录"
                    return@TextButton
                }
                busy = true
                status = "正在跳转到移动首页并捕获用量接口…"
                scope.launch {
                    // 若还没捕获到余量/余额接口，主动打开 newHome 并等待页面 JS 发出请求（最多 6s）
                    if (capturedMargin == null || capturedBalance == null) {
                        wv?.evaluateJavascript(hookScript, null)
                        val curUrl = wv?.url.orEmpty()
                        if (!curUrl.contains("/spa/main/newHome")) {
                            wv?.loadUrl(MobileClient.HOME_URL)
                        } else {
                            wv?.reload()
                        }
                        var waitedMs = 0
                        while (waitedMs < 6000) {
                            delay(250)
                            waitedMs += 250
                            if (capturedMargin != null && capturedBalance != null) break
                        }
                    }
                    val freshCookies = CookieManager.getInstance()
                        .getCookie("https://wx.10086.cn").orEmpty().ifBlank { cookies }
                    status = "正在读取移动用量…"
                    val script = """
                        (async () => {
                          try {
                            const r = await fetch('https://wx.10086.cn/website/serviceMargin/getMainPlan?t=' + Date.now(), {
                              method: 'GET', credentials: 'include',
                              headers: {'Accept':'application/json, text/plain, */*','X-Requested-With':'XMLHttpRequest'}
                            });
                            const text = await r.text();
                            const pageText = document.body ? document.body.innerText : '';
                            return JSON.stringify({ ok: r.ok, body: text, pageText: pageText });
                          } catch(e) {
                            return JSON.stringify({ ok: false, error: String(e), pageText: document.body ? document.body.innerText : '' });
                          }
                        })();
                    """.trimIndent()
                    wv?.evaluateJavascript(script) { rawResult ->
                        scope.launch {
                            val unwrapped = rawResult?.let {
                                runCatching { JSONTokener(it).nextValue().toString() }.getOrNull()
                            }.orEmpty()
                            val wrapper = runCatching { JSONObject(unwrapped) }.getOrNull()
                            val body = wrapper?.optString("body").orEmpty().ifBlank { capturedMainPlan.orEmpty() }
                            val pageText = wrapper?.optString("pageText").orEmpty()
                            val mainJson = runCatching { JSONObject(MobileClient.aesDecryptHexIfNeeded(body)) }.getOrNull()
                            val marginJson = capturedMargin?.let {
                                runCatching { JSONObject(MobileClient.aesDecryptHexIfNeeded(it)) }.getOrNull()
                            }
                            val balJson = capturedBalance?.let {
                                runCatching { JSONObject(MobileClient.aesDecryptHexIfNeeded(it)) }.getOrNull()
                            }
                            val nextLabel = label.ifBlank {
                                "卡${CarrierCredentialStore.loadAccounts(context).size + 1}"
                            }
                            val account = CarrierAccount(
                                id = "mobile_${System.currentTimeMillis()}",
                                type = CarrierType.MOBILE,
                                label = nextLabel,
                                mobileCookies = freshCookies,
                                mobileMarginUrl = capturedMarginUrl,
                                mobileBalanceUrl = capturedBalanceUrl,
                            )
                            if (!CarrierCredentialStore.upsertAccount(context, account)) {
                                status = "保存失败：本机加密存储不可用"
                                Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
                                busy = false
                                return@launch
                            }
                            val snapshot = MobileClient.parseResponses(mainJson, marginJson, balJson, pageText, "")
                            if (snapshot.planName.isNotBlank() || snapshot.balanceYuan != null || snapshot.flowTotalGb != null) {
                                CarrierCacheRepository.writeCache(context, account.id, snapshot)
                            }
                            Toast.makeText(
                                context,
                                "移动账号已保存（已捕获：${capturedNames.size} 个接口）",
                                Toast.LENGTH_SHORT,
                            ).show()
                            busy = false
                            onSuccess()
                        }
                    } ?: run {
                        busy = false
                    }
                }
            },
            enabled = !busy,
            colors = ButtonDefaults.textButtonColorsPrimary(),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        )
        Text(
            text = "当前状态：$status\n已捕获接口：${if (capturedNames.isEmpty()) "暂无" else capturedNames.joinToString("、")}",
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

private fun parseCookieHeader(header: String): Map<String, String> {
    val map = LinkedHashMap<String, String>()
    header.split(";").forEach { part ->
        val idx = part.indexOf('=')
        if (idx > 0) {
            val k = part.substring(0, idx).trim()
            val v = part.substring(idx + 1).trim()
            if (k.isNotEmpty()) map[k] = v
        }
    }
    return map
}
