package com.pocketaction.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.ActivityTestRule
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    @get:Rule
    val activityRule = ActivityTestRule(MainActivity::class.java)

    @Test
    fun homeScreenShowsPrimarySections() {
        onView(withText("Pocket Action")).check(matches(isDisplayed()))
        onView(withText("Input")).check(matches(isDisplayed()))
        onView(withText("Quick Actions")).check(matches(isDisplayed()))
        onView(withText("Workspace")).perform(scrollTo()).check(matches(isDisplayed()))
        onView(withText("Recent Captures")).perform(scrollTo()).check(matches(isDisplayed()))
    }
}
