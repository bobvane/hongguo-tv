package com.bobvane.hongguotv.data

import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * CF-OUG GitHub 加速网关客户端封装（BASE = https://gh.bobvane.top）。
 *
 * - 令牌按 scope 申请并内存缓存（15 分钟，到期前 30 秒刷新；401 强制刷新重试）。
 * - Release 附件必须用精确 `asset:owner/repo/<原始tag>/<asset>` 范围令牌；
 *   `repo:owner/repo` 仅用于 Raw / Codeload / 只读 Git，不能下载附件。
 * - 客户端不内置任何永久密钥或管理员密码；所有下载带 Authorization: Bearer <短期令牌>。
 */
object GhOugGateway {
    const val BASE = "https://gh.bobvane.top"
    const val OWNER = "bobvane"
    const val REPO = "hongguo-tv"

    /** UTF-8 base64url，无 '=' 填充；v0.9.7 → djAuOS43（android.util.Base64 兼容 API 21+）。 */
    fun b64u(s: String): String = Base64.encodeToString(
        s.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
    )

    fun assetUrl(tag: String, asset: String): String =
        "$BASE/gh/$OWNER/$REPO/releases/download/${b64u(tag)}/$asset"

    fun rawUrl(ref: String, path: String): String =
        "$BASE/gh/$OWNER/$REPO/raw/${b64u(ref)}/$path"

    fun archiveUrl(ref: String, ext: String = "zip"): String =
        "$BASE/gh/$OWNER/$REPO/archive/refs/tags/${b64u(ref)}.$ext"

    object TokenManager {
        private data class Cached(val token: String, val scope: String, val expiresAt: Long)
        private val lock = Any()
        private var cached: Cached? = null

        fun assetScope(tag: String, asset: String): String = "asset:$OWNER/$REPO/$tag/$asset"
        fun repoScope(): String = "repo:$OWNER/$REPO"

        /** 按目标类型申请短期令牌；默认复用缓存，force=true 强制刷新。 */
        fun token(scope: String, force: Boolean = false): String = synchronized(lock) {
            val now = System.currentTimeMillis()
            if (!force) {
                cached?.let { if (it.scope == scope && it.expiresAt - 30_000L > now) return it.token }
            }
            val conn = (URL("$BASE/v1/auth/token").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 15_000
                doOutput = true
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                conn.outputStream.use { it.write(JSONObject().put("scope", scope).toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val body = (if (code == 200) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code != 200) error("网关令牌申请失败：HTTP $code ${errorMessage(body)}")
                val o = JSONObject(body)
                val token = o.optString("token")
                if (token.isBlank()) error("网关令牌申请失败：返回空 token")
                val expiresIn = o.optLong("expires_in", 900L).coerceIn(60L, 900L)
                cached = Cached(token, scope, now + expiresIn * 1000L)
                Log.d("ohg", "oug token ok scope=$scope expires_in=${expiresIn}s")
                token
            } finally {
                conn.disconnect()
            }
        }

        fun assetToken(tag: String, asset: String, force: Boolean = false): String =
            token(assetScope(tag, asset), force)

        fun repoToken(force: Boolean = false): String = token(repoScope(), force)

        fun invalidate(scope: String) = synchronized(lock) {
            if (cached?.scope == scope) cached = null
        }
    }

    /** 解析网关错误体 {"error":{"code":"...","message":"..."}}。 */
    fun errorMessage(body: String?): String {
        if (body.isNullOrBlank()) return ""
        return runCatching {
            val err = JSONObject(body).optJSONObject("error")
            val code = err?.optString("code").orEmpty()
            val msg = err?.optString("message").orEmpty()
            listOfNotNull(code.takeIf { it.isNotBlank() }, msg.takeIf { it.isNotBlank() }).joinToString(" ")
        }.getOrDefault("")
    }
}
