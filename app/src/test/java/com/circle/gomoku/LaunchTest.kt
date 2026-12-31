package com.circle.gomoku

import android.view.ViewGroup
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 30, 33], qualifiers = "w192dp-h192dp-round")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LaunchTest {
    @Test
    fun launchesWithoutCrash() {
        val c = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = c.get()
        // 让首帧组合与布局跑完
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val root = a.findViewById<ViewGroup>(android.R.id.content)
        println("CONTENT children=" + root.childCount + " w=" + root.width + " h=" + root.height)
        c.pause().stop().destroy()
    }
}
