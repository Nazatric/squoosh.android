package app.squoosh.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {

    private val appSettings by lazy { AppSettings(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Edge-to-edge so system gesture navigation and the navigation bar work
        // over our layout; Scaffold handles the safe-area insets.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SquooshTheme(
                themeMode = appSettings.themeMode,
                oledBlack = appSettings.oledBlack,
                dynamicColor = appSettings.dynamicColor && appSettings.supportsDynamicColor,
            ) {
                SquooshApp(appSettings = appSettings)
            }
        }
    }
}
