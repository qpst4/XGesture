package com.slideindex.app.settings

/** 「音乐识别」动作使用的识别引擎（#178）。 */
enum class MusicRecognitionEngine(val id: Int) {
    /** 自动：已装 Shazam 且具备提权时走 Shazam 后台静默磁贴，否则回落 Google 听歌识曲。 */
    AUTO(0),

    /** Shazam 单次后台静默识曲（FloatingShazamTileService）。 */
    SHAZAM_SINGLE(1),

    /** Shazam 持续自动识曲（AutoTaggingTileService）。 */
    SHAZAM_AUTO(2),

    /** Google 听歌识曲（Sound Search Intent，优先小窗启动）。 */
    GOOGLE_SOUND_SEARCH(3),
    ;

    companion object {
        fun fromId(id: Int): MusicRecognitionEngine =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}
