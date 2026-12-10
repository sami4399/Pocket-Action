package com.pocketaction.app

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.ActivityTestRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    @get:Rule
    val activityRule = ActivityTestRule(MainActivity::class.java)

    @Test
    fun homeScreenContainsPrimarySections() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()

        val renderedText = mutableSetOf<String>()
        instrumentation.runOnMainSync {
            fun collectVisibleText(view: View) {
                if (view.visibility != View.VISIBLE) return
                if (view is TextView) {
                    renderedText += view.text?.toString().orEmpty()
                }
                if (view is ViewGroup) {
                    for (index in 0 until view.childCount) {
                        collectVisibleText(view.getChildAt(index))
                    }
                }
            }

            collectVisibleText(activityRule.activity.window.decorView)
        }

        listOf("Pocket Action", "Input", "Quick Actions", "Workspace", "Recent Captures")
            .forEach { section ->
                assertTrue("Home screen should contain '$section'", section in renderedText)
            }
    }
}
