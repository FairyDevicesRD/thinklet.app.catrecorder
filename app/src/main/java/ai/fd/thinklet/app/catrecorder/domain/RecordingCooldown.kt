package ai.fd.thinklet.app.catrecorder.domain

/**
 * 録画を自動では始めない期間（クールダウン）。
 * 録画を終えた直後や手で止めた直後に、まだ映っている猫ですぐ録画が始まらないようにする。
 * 重なったら、遅く明けるほうが残る（手で止めた 30 秒を、録画の完了の 10 秒で縮めない）。
 *
 * スレッドセーフではないため、1 つのスレッドから呼び出すこと。
 */
class RecordingCooldown {
    /** クールダウンが明ける時刻。始めていなければ null */
    private var endsAtMillis: Long? = null

    fun start(
        nowMillis: Long,
        durationMillis: Long,
    ) {
        endsAtMillis = maxOf(endsAtMillis ?: Long.MIN_VALUE, nowMillis + durationMillis)
    }

    fun isActive(nowMillis: Long): Boolean = remainingMillis(nowMillis) > 0L

    /** クールダウンが明けるまでの残り。明けていれば 0 */
    fun remainingMillis(nowMillis: Long): Long = endsAtMillis?.let { (it - nowMillis).coerceAtLeast(0L) } ?: 0L
}
