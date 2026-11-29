package info.cafferata.molenwind

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import org.osmdroid.config.Configuration

val Oranje = Color(0xFFFF9500)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // OSM-tegelbeleid: een eigen user-agent per app.
        Configuration.getInstance().apply {
            load(this@MainActivity, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = packageName
        }
        // Debug: `adb shell am start -n info.cafferata.molenwind/.MainActivity --es startTab kaart` (screenshots/tests).
        val startTab = intent.getStringExtra("startTab") ?: "molen"
        setContent { MolenwindThema { Hoofdscherm(startTab) } }
    }
}

@Composable
fun MolenwindThema(inhoud: @Composable () -> Unit) {
    val schema = if (isSystemInDarkTheme())
        darkColorScheme(primary = Oranje, secondary = Oranje, onPrimary = Color.White)
    else
        lightColorScheme(primary = Oranje, secondary = Oranje, onPrimary = Color.White)
    MaterialTheme(colorScheme = schema, content = inhoud)
}

@Composable
private fun Hoofdscherm(startTab: String) {
    var tab by rememberSaveable { mutableStateOf(startTab) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(tab == "molen", { tab = "molen" }, { Icon(Icons.Filled.Air, null) },
                    label = { Text(stringResource(R.string.tab_mijn_molen)) })
                NavigationBarItem(tab == "kaart", { tab = "kaart" }, { Icon(Icons.Filled.Map, null) },
                    label = { Text(stringResource(R.string.tab_ontdekken)) })
                NavigationBarItem(tab == "over", { tab = "over" }, { Icon(Icons.Filled.Favorite, null) },
                    label = { Text(stringResource(R.string.tab_over)) })
            }
        },
    ) { padding ->
        val m = Modifier.padding(padding)
        when (tab) {
            "kaart" -> KaartScherm(m)
            "over" -> OverScherm(m)
            else -> MijnMolenScherm(m)
        }
    }
}
