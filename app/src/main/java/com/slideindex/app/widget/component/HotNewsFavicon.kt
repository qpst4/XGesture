package com.slideindex.app.widget.component

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * 热点资讯的数据源图标（favicon）。
 *
 * 加载顺序：内存 [LruCache] → `cacheDir/hot_news_icons/<id>.png` → Google s2 favicon →
 * `https://<host>/favicon.ico`；单次网络请求 5s 超时，失败返回 null，由调用方回退到「首字圆牌」。
 *
 * 磁盘缓存只落在 `cacheDir`：系统可随时清理、丢了重新下载即可，属于可重建的运行态数据，
 * 不参与设置备份（AGENTS 第八条只登记需要恢复的数据）。
 */
object HotNewsFavicon {

    private const val NETWORK_TIMEOUT_MS = 5_000
    private const val MAX_IMAGE_BYTES = 512 * 1024

    /** sourceId → favicon。一个源一张图，key 用 sourceId 而不是 host（贴吧与百度共用域名）。 */
    private val memory = LruCache<String, ImageBitmap>(48)

    /** sourceId → 从 favicon 提取的主色 ARGB。 */
    private val accentMemory = LruCache<String, Int>(48)

    private val hosts: Map<String, String> = mapOf(
        "baidu" to "baidu.com",
        "toutiao" to "toutiao.com",
        "bili" to "bilibili.com",
        "github" to "github.com",
        "juejin" to "juejin.cn",
        "weibo" to "weibo.com",
        "zhihu" to "zhihu.com",
        "douyin" to "douyin.com",
        "thepaper" to "thepaper.cn",
        "tieba" to "tieba.baidu.com",
        "hupu" to "hupu.com",
        "v2ex" to "v2ex.com",
        "xueqiu" to "xueqiu.com",
        "ithome" to "ithome.com",
        "sspai" to "sspai.com",
        "ifanr" to "ifanr.com",
        "geekpark" to "geekpark.net",
        "leiphone" to "leiphone.com",
        "solidot" to "solidot.org",
    )

    /** 未知 sourceId（自定义 RSS 源）返回 null，调用方直接走首字圆牌。 */
    fun hostFor(sourceId: String): String? = hosts[sourceId]

    /** 同步读内存缓存，供 composable 首帧直接出图，避免「先圆牌再闪成图标」。 */
    fun peek(sourceId: String): ImageBitmap? = memory.get(sourceId)

    /** 同步读图标主色缓存，未提取过返回 null。 */
    fun peekAccentColor(sourceId: String): Color? = accentMemory.get(sourceId)?.let { Color(it) }

    suspend fun load(context: Context, sourceId: String, host: String): ImageBitmap? {
        if (host.isBlank()) return null
        memory.get(sourceId)?.let { cached ->
            if (accentMemory.get(sourceId) == null) {
                extractAndCacheAccent(sourceId, cached)
            }
            return cached
        }
        return withContext(Dispatchers.IO) {
            memory.get(sourceId)?.let { cached ->
                if (accentMemory.get(sourceId) == null) {
                    extractAndCacheAccent(sourceId, cached)
                }
                return@withContext cached
            }
            val file = diskFile(context, sourceId)
            if (file.isFile) {
                val cached = runCatching { file.readBytes() }.getOrNull()?.let { decode(it) }
                if (cached != null) {
                    memory.put(sourceId, cached)
                    extractAndCacheAccent(sourceId, cached)
                    return@withContext cached
                }
                // 文件损坏 / 磁盘上的不是图片：删掉重下，别每次启动都踩同一颗雷。
                runCatching { file.delete() }
            }
            val bytes = fetch("https://www.google.com/s2/favicons?sz=64&domain=$host")
                ?: fetch("https://$host/favicon.ico")
                ?: return@withContext null
            val bitmap = decode(bytes) ?: return@withContext null
            memory.put(sourceId, bitmap)
            extractAndCacheAccent(sourceId, bitmap)
            runCatching { writePng(file, bitmap) }
            bitmap
        }
    }

    private fun extractAndCacheAccent(sourceId: String, image: ImageBitmap) {
        if (accentMemory.get(sourceId) != null) return
        val argb = extractAccentArgb(image.asAndroidBitmap()) ?: return
        accentMemory.put(sourceId, argb)
    }

    /**
     * 从源图标缩略图提取主色 ARGB：缩至不超过 32×32 后按色相 24 桶加权统计，
     * 过滤透明、低饱和、过暗与近白像素，取权重最高桶的加权平均 RGB。
     */
    private fun extractAccentArgb(source: Bitmap): Int? {
        if (source.width < 8 || source.height < 8) return null
        val scaled = if (source.width > 32 || source.height > 32) {
            Bitmap.createScaledBitmap(source, 32, 32, true)
        } else {
            source
        }
        return try {
            val count = scaled.width * scaled.height
            val pixels = IntArray(count)
            scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
            val weights = FloatArray(24)
            val sumR = FloatArray(24)
            val sumG = FloatArray(24)
            val sumB = FloatArray(24)
            val hsv = FloatArray(3)
            var validCount = 0
            for (px in pixels) {
                if (((px ushr 24) and 0xFF) < 140) continue
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                android.graphics.Color.RGBToHSV(r, g, b, hsv)
                val sat = hsv[1]
                val value = hsv[2]
                if (sat < 0.22f || value < 0.18f || (value > 0.96f && sat < 0.28f)) continue
                validCount++
                val bucket = ((hsv[0] / 360f) * 24f).toInt().coerceIn(0, 23)
                val w = 0.4f * sat + 0.6f * value
                weights[bucket] += w
                sumR[bucket] += r * w
                sumG[bucket] += g * w
                sumB[bucket] += b * w
            }
            if (validCount < 4) return null
            var bestBucket = -1
            var bestWeight = 0f
            for (i in 0 until 24) {
                if (weights[i] > bestWeight) {
                    bestWeight = weights[i]
                    bestBucket = i
                }
            }
            if (bestBucket < 0 || bestWeight <= 0f) return null
            android.graphics.Color.rgb(
                (sumR[bestBucket] / bestWeight).roundToInt().coerceIn(0, 255),
                (sumG[bestBucket] / bestWeight).roundToInt().coerceIn(0, 255),
                (sumB[bestBucket] / bestWeight).roundToInt().coerceIn(0, 255),
            )
        } finally {
            if (scaled !== source) {
                scaled.recycle()
            }
        }
    }

    private fun diskFile(context: Context, sourceId: String): File {
        val dir = File(context.cacheDir, "hot_news_icons").apply { mkdirs() }
        val safeId = sourceId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(dir, "$safeId.png")
    }

    private fun fetch(url: String): ByteArray? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = NETWORK_TIMEOUT_MS
            readTimeout = NETWORK_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "image/*")
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Version/4.0 Chrome/120.0 Mobile Safari/537.36",
            )
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.use { readAtMost(it, MAX_IMAGE_BYTES) }
        } finally {
            runCatching { conn.disconnect() }
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    private fun readAtMost(input: InputStream, limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            if (out.size() > limit) return null
        }
        return out.toByteArray()
    }

    private fun decode(bytes: ByteArray): ImageBitmap? = runCatching {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
        ?.takeIf { it.width > 0 && it.height > 0 }
        ?.asImageBitmap()

    private fun writePng(file: File, bitmap: ImageBitmap) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().use { out ->
            bitmap.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        if (!tmp.renameTo(file)) {
            file.writeBytes(tmp.readBytes())
            tmp.delete()
        }
    }

    // ---------------------------------------------------------------- 首字圆牌

    /** 首字圆牌底色：按 sourceId hash 取固定色，同一源任何时候都是同一个颜色。 */
    private val fallbackPalette = listOf(
        Color(0xFF4C6EF5),
        Color(0xFFE8590C),
        Color(0xFF2F9E44),
        Color(0xFF9C36B5),
        Color(0xFFC92A2A),
        Color(0xFF1971C2),
        Color(0xFFE67700),
        Color(0xFF5F3DC4),
        Color(0xFF0B7285),
        Color(0xFFA61E4D),
    )

    fun fallbackColor(sourceId: String): Color {
        val index = (sourceId.hashCode() and 0x7FFF_FFFF) % fallbackPalette.size
        return fallbackPalette[index]
    }
}

/**
 * 一个小圆图标：有 favicon 用 favicon，加载中 / 失败 / 未知源回退成「首字圆牌」。
 *
 * 尺寸随调用方给（tab 用 18dp，面板里可以更小）；圆牌文字固定白色，保证在
 * [HotNewsFavicon.fallbackColor] 的十种底色上都可读。favicon 垫一层白底：很多站点的
 * favicon 是透明背景 + 深色图形，直接铺在深色玻璃面板上会看不见。
 */
@Composable
fun HotNewsSourceIcon(
    sourceId: String,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    val context = LocalContext.current
    var icon by remember(sourceId) { mutableStateOf(HotNewsFavicon.peek(sourceId)) }
    LaunchedEffect(sourceId) {
        if (icon != null) return@LaunchedEffect
        val host = HotNewsFavicon.hostFor(sourceId) ?: return@LaunchedEffect
        icon = HotNewsFavicon.load(context, sourceId, host) ?: HotNewsFavicon.peek(sourceId)
    }
    val loaded = icon
    if (loaded != null) {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = loaded,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(1.dp)
                    .clip(CircleShape),
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(HotNewsFavicon.fallbackColor(sourceId)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label.trim().take(1).ifBlank { "·" },
                color = Color.White,
                fontSize = (size.value * 0.52f).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** 获取数据源图标提取出的主色；未知源或加载失败时返回 null。 */
@Composable
fun rememberHotSourceAccentColor(sourceId: String?): Color? {
    if (sourceId.isNullOrBlank()) return null
    val context = LocalContext.current
    var accent by remember(sourceId) { mutableStateOf(HotNewsFavicon.peekAccentColor(sourceId)) }
    LaunchedEffect(sourceId) {
        if (accent != null) return@LaunchedEffect
        val host = HotNewsFavicon.hostFor(sourceId) ?: return@LaunchedEffect
        HotNewsFavicon.load(context, sourceId, host)
        accent = HotNewsFavicon.peekAccentColor(sourceId)
    }
    return accent
}

data class HotRankBadgeColors(
    val background: Color,
    val content: Color,
)

/**
 * 榜单第 1～3 名序号徽标配色（由深到浅）：
 * - 第 1 名：主色实心底 + 自动对比度白/深灰字；
 * - 第 2 名：主色半透明底（深色 0.28 / 浅色 0.20）+ HSV 调优同色系字；
 * - 第 3 名：主色更浅半透明底（深色 0.18 / 浅色 0.12）+ HSV 调优同色系字；
 * - 第 4 名起：中性浅灰底 + 次要文字色。
 */
fun hotRankBadgeColors(
    rank: Int,
    accent: Color?,
    isDark: Boolean,
    fallbackAccent: Color,
    normalBackground: Color,
    normalContent: Color,
): HotRankBadgeColors {
    if (rank !in 1..3) {
        return HotRankBadgeColors(normalBackground, normalContent)
    }
    val base = accent ?: fallbackAccent
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(base.toArgb(), hsv)
    if (isDark) {
        hsv[1] = hsv[1].coerceIn(0.45f, 0.85f)
        hsv[2] = hsv[2].coerceAtLeast(0.78f)
    } else {
        hsv[1] = hsv[1].coerceAtLeast(0.55f)
        hsv[2] = hsv[2].coerceAtMost(0.66f)
    }
    val tunedTextColor = Color(android.graphics.Color.HSVToColor(hsv))
    return when (rank) {
        1 -> HotRankBadgeColors(
            background = base,
            content = if (base.luminance() > 0.56f) Color(0xFF1A1A1A) else Color.White,
        )
        2 -> HotRankBadgeColors(
            background = base.copy(alpha = if (isDark) 0.28f else 0.20f),
            content = tunedTextColor,
        )
        else -> HotRankBadgeColors(
            background = base.copy(alpha = if (isDark) 0.18f else 0.12f),
            content = tunedTextColor,
        )
    }
}

/**
 * 榜单序号方块徽标：关掉 Android 默认字体上下留白（includeFontPadding=false）并居中裁剪行高，
 * 保证数字在 18dp / 20dp 小圆角方块里严格上下居中。
 */
@Composable
fun HotRankBadge(
    rank: Int,
    accentColor: Color?,
    isDark: Boolean,
    fallbackAccent: Color,
    normalBackground: Color,
    normalContent: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    cornerRadius: Dp = 5.5.dp,
    fontSize: TextUnit = 11.sp,
) {
    val colors = hotRankBadgeColors(
        rank = rank,
        accent = accentColor,
        isDark = isDark,
        fallbackAccent = fallbackAccent,
        normalBackground = normalBackground,
        normalContent = normalContent,
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius))
            .background(colors.background),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (rank > 0) rank.toString() else "·",
            style = TextStyle(
                fontSize = fontSize,
                lineHeight = fontSize,
                fontWeight = if (rank in 1..3) FontWeight.Bold else FontWeight.Normal,
                color = colors.content,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both,
                ),
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}
