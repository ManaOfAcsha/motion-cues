package io.github.manaofacsha.ridedots.ui

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets

/**
 * 2026-12-16 안드로이드 15+ 에서 targetSdk 35 이상(play 판 36)이면 화면이 시스템 막대 밑까지 그려진다(edge-to-edge 강제, 16 부터는 끌 수도 없음).
 * 이때 android:fitsSystemWindows="true" 는 뷰의 원래 여백(padding)을 시스템 막대 크기로 **덮어써서**
 * 첫 안내·호흡 도우미 화면의 좌우 여백이 0 이 되고, fitsSystemWindows 가 없는 진단 화면은 상태 표시줄 밑으로 들어갔다(rd36 캡처로 확인).
 * → 원래 여백 + 시스템 막대·카메라 구멍 크기를 더한다. edge-to-edge 가 강제되지 않는 경우(github 판 targetSdk 34 등)는 아무것도 안 한다.
 */
object EdgeInsets {
    fun enforced(a: Activity): Boolean = Build.VERSION.SDK_INT >= 35 && a.applicationInfo.targetSdkVersion >= 35

    /** setContentView 바로 뒤에 부른다. 내용 맨 바깥 뷰에 적용. */
    fun keepPadding(a: Activity) {
        if (!enforced(a) || Build.VERSION.SDK_INT < 35) return
        val root = a.findViewById<ViewGroup>(android.R.id.content)?.getChildAt(0) ?: return
        apply(root)
    }

    fun apply(v: View) {
        if (Build.VERSION.SDK_INT < 30) return
        val l = v.paddingLeft; val t = v.paddingTop; val r = v.paddingRight; val b = v.paddingBottom
        v.setOnApplyWindowInsetsListener { view, insets ->
            val s = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            view.setPadding(l + s.left, t + s.top, r + s.right, b + s.bottom)
            insets
        }
        v.requestApplyInsets()
    }
}
