package com.staticvish.motoconvoy

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import com.staticvish.motoconvoy.ui.ConvoyHudScreen
import org.osmdroid.config.Configuration

class MainActivity : ComponentActivity() {

    private val deepLinkedCode = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().load(this, android.preference.PreferenceManager.getDefaultSharedPreferences(this))
        Configuration.getInstance().userAgentValue = "MotoConvoy/1.0 ($packageName)"
        handleIntent(intent)

        setContent {
            ConvoyHudScreen(initialJoinCode = deepLinkedCode.value)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        val code = uri.getQueryParameter("code")
        if (!code.isNullOrBlank()) {
            deepLinkedCode.value = code.uppercase()
        }
    }
}
