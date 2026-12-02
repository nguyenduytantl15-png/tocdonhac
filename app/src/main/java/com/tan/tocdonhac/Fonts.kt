package com.tan.tocdonhac

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView

/**
 * Font Be Vietnam Pro (tải tự động khi build, nằm trong assets/fonts).
 * Nếu không có file font thì app vẫn chạy bằng font hệ thống.
 *
 * Gắn android:tag cho TextView: "f_bold", "f_semi", "f_medium" để chọn độ đậm.
 */
object Fonts {
    var regular: Typeface? = null
    var medium: Typeface? = null
    var semi: Typeface? = null
    var bold: Typeface? = null
    private var loaded = false

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        fun f(name: String): Typeface? = try {
            Typeface.createFromAsset(ctx.assets, "fonts/$name")
        } catch (e: Exception) {
            null
        }
        regular = f("BeVietnamPro-Regular.ttf")
        medium = f("BeVietnamPro-Medium.ttf") ?: regular
        semi = f("BeVietnamPro-SemiBold.ttf") ?: medium
        bold = f("BeVietnamPro-Bold.ttf") ?: semi
    }

    fun apply(v: View) {
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) apply(v.getChildAt(i))
        } else if (v is TextView) {
            style(v)
        }
    }

    fun style(tv: TextView, forced: String? = null) {
        val tag = forced ?: (tv.tag as? String)
        val tf = when {
            tag == "f_bold" -> bold
            tag == "f_semi" -> semi
            tag == "f_medium" -> medium
            tv.typeface?.isBold == true -> semi
            tv is Button -> semi
            else -> regular
        } ?: return
        tv.typeface = tf
    }
}
