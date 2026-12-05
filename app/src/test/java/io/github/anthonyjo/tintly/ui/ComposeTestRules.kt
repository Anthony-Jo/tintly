package io.github.anthonyjo.tintly.ui

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.robolectric.Shadows.shadowOf

/**
 * createComposeRule() launches an empty ComponentActivity, which the app manifest does not
 * declare. Register it with Robolectric's package manager first (no test manifest needed).
 */
class ComposeHostRule private constructor(
    val compose: ComposeContentTestRule,
    private val chain: TestRule,
) : TestRule by chain {

    companion object {
        fun create(): ComposeHostRule {
            val compose = createComposeRule()
            val register = object : ExternalResource() {
                override fun before() {
                    val context = ApplicationProvider.getApplicationContext<android.content.Context>()
                    shadowOf(context.packageManager)
                        .addActivityIfNotPresent(ComponentName(context, ComponentActivity::class.java))
                }
            }
            return ComposeHostRule(compose, RuleChain.outerRule(register).around(compose))
        }
    }
}
