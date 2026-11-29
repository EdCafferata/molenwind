package info.cafferata.molenwind

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Zoekbare lijst om "mijn molen" te kiezen (alleen windmolens). Met locatie staan de dichtstbijzijnde bovenaan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MolenKiezer(onSluit: () -> Unit, gekozen: (Molen) -> Unit) {
    val context = LocalContext.current
    val store = remember { MolenStore.van(context) }
    val locatie = remember { Locatie.van(context) }
    var zoek by remember { mutableStateOf("") }
    val vraag = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) locatie.ververs() }
    LaunchedEffect(Unit) {
        if (locatie.heeftToestemming) locatie.ververs() else vraag.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    val resultaten = if (zoek.isBlank()) store.windmolens else store.windmolens.filter {
        it.naam.contains(zoek, ignoreCase = true) || it.plaats.contains(zoek, ignoreCase = true)
    }
    val inDeBuurt = if (locatie.plek == null || zoek.isNotBlank()) emptyList()
    else store.windmolens.sortedBy { locatie.afstand(it) ?: Float.MAX_VALUE }.take(5)

    Dialog(onSluit, DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.kies_je_molen)) },
                actions = { IconButton(onSluit) { Icon(Icons.Filled.Close, stringResource(R.string.sluit)) } },
            )
        }) { p ->
            Column(Modifier.padding(p).fillMaxSize()) {
                OutlinedTextField(
                    zoek, { zoek = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text(stringResource(R.string.naam_of_plaats)) },
                    leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true,
                )
                // Zodra de molens in de buurt bekend zijn, bovenaan beginnen (anders blijft de lijst op de oude plek staan).
                val lijst = rememberLazyListState()
                LaunchedEffect(inDeBuurt.isNotEmpty()) { lijst.scrollToItem(0) }
                LazyColumn(state = lijst) {
                    if (inDeBuurt.isNotEmpty()) {
                        item { Kop(stringResource(R.string.in_de_buurt)) }
                        items(inDeBuurt, key = { "b" + it.id }) { Rij(it, locatie, gekozen) }
                        item { Kop(stringResource(R.string.alle_molens)) }
                    }
                    items(resultaten, key = { it.id }) { Rij(it, locatie, gekozen) }
                }
            }
        }
    }
}

@Composable
private fun Kop(tekst: String) {
    Text(tekst, Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp), fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Rij(molen: Molen, locatie: Locatie, gekozen: (Molen) -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clickable { gekozen(molen) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(molen.naam)
            Text("${molen.plaats} · ${molen.functieLokaal(context)}", fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        locatie.afstand(molen)?.let {
            Text(it.leesbaar(), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    HorizontalDivider(Modifier.padding(start = 16.dp))
}
