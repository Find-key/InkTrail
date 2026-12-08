package com.inktrail.reader

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inktrail.reader.domain.model.ReaderPreferences
import com.inktrail.reader.domain.repository.ReaderPreferencesRepository
import com.inktrail.reader.ui.navigation.InkTrailNavHost
import com.inktrail.reader.ui.theme.InkTrailTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

class VolumeKeyHandlerHolder {
    var handler: ((Int) -> Boolean)? = null
}

val LocalVolumeKeyInterceptor = staticCompositionLocalOf<VolumeKeyHandlerHolder?> { null }

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesRepository: ReaderPreferencesRepository

    private val volumeKeyHolder = VolumeKeyHandlerHolder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val prefs by preferencesRepository.preferences.collectAsStateWithLifecycle(
                initialValue = ReaderPreferences()
            )
            InkTrailTheme(
                useDynamicColor = prefs.useDynamicColor,
                einkMode = prefs.einkMode
            ) {
                CompositionLocalProvider(LocalVolumeKeyInterceptor provides volumeKeyHolder) {
                    InkTrailNavHost(einkMode = prefs.einkMode)
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (volumeKeyHolder.handler?.invoke(keyCode) == true) {
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
