package io.legado.app.ui.about

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.legado.app.R

/**
 * SPEC-281: fixed public profiles. URIs are constants so no page-provided
 * string can turn into an arbitrary intent.
 */
enum class AboutSocialPlatform(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
    val appUri: String,
    val webUrl: String,
) {
    Douyin(
        labelRes = R.string.about_social_douyin,
        iconRes = R.drawable.ic_about_douyin,
        appUri = "",
        webUrl = "https://v.douyin.com/Fof7TwOPMzc/",
    ),
    Xiaohongshu(
        labelRes = R.string.about_social_xiaohongshu,
        iconRes = R.drawable.ic_about_xiaohongshu,
        appUri = "xhsdiscover://user/68c0d554000000001900c9bf",
        webUrl = "https://www.xiaohongshu.com/user/profile/68c0d554000000001900c9bf",
    ),
    Coolapk(
        labelRes = R.string.about_social_coolapk,
        iconRes = R.drawable.ic_about_coolapk,
        appUri = "coolmarket://u/33979031",
        webUrl = "https://www.coolapk.com/u/33979031",
    ),
    Bilibili(
        labelRes = R.string.about_social_bilibili,
        iconRes = R.drawable.ic_about_bilibili,
        appUri = "bilibili://space/109045145",
        webUrl = "https://space.bilibili.com/109045145",
    ),
    X(R.string.x_social_x, R.drawable.ic_about_x, "", "https://x.com/Cjiuzang"),
}

enum class AboutSocialOpenResult {
    Opened,
    NotInstalled,
    Failed,
}

object AboutSocialLauncher {

    fun open(context: Context, platform: AboutSocialPlatform): AboutSocialOpenResult {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(platform.appUri)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            AboutSocialOpenResult.Opened
        } catch (_: ActivityNotFoundException) {
            AboutSocialOpenResult.NotInstalled
        } catch (_: SecurityException) {
            AboutSocialOpenResult.Failed
        } catch (_: Exception) {
            AboutSocialOpenResult.Failed
        }
    }
}
