package app.squoosh.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Edge-to-edge so system gesture navigation and the navigation bar work
        // over our layout; Scaffold handles the safe-area insets.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SquooshTheme {
                SquooshApp()
            }
        }
    }
}
