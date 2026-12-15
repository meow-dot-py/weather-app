package cl.nestorida.weather

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.nestorida.weather.ui.WeatherScreen
import cl.nestorida.weather.ui.WeatherViewModel
import cl.nestorida.weather.ui.theme.WeatherTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)

        val container = (application as WeatherApplication).appContainer
        val vmFactory = WeatherViewModel.Factory(
            repository = container.weatherRepository,
            userPrefsStore = container.userPrefsStore,
        )

        setContent {
            WeatherTheme {
                val vm: WeatherViewModel = viewModel(factory = vmFactory)
                WeatherScreen(viewModel = vm)
            }
        }
    }
}
