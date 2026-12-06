package me.magnum.melonds.multiplayer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.magnum.melonds.R
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.ui.theme.SpaceGrotesk
import me.magnum.melonds.ui.theme.watermelon

@Composable
internal fun LobbyRomPicker(
    mode: LobbyRomChoice,
    roms: List<Rom>,
    selected: Rom?,
    canReset: Boolean,
    error: Boolean,
    onReset: () -> Unit,
    onPick: (Rom) -> Unit,
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(roms.isEmpty()) { runCatching { focus.requestFocus() } }
    MultiplayerSheet(onDismiss, Modifier.widthIn(max = 540.dp).fillMaxWidth()) {
        Text(
            stringResource(if (mode == LobbyRomChoice.COMPATIBLE) R.string.mp_choose_compatible else R.string.mp_other_games),
            color = watermelon.text, fontFamily = SpaceGrotesk, fontSize = 21.sp, fontWeight = FontWeight.Bold,
        )
        if (roms.isEmpty()) Text(stringResource(R.string.mp_no_local_titles), color = watermelon.text2)
        if (error) Text(stringResource(R.string.mp_selection_changed), color = watermelon.text)
        if (canReset) {
            MenuTile(onReset, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                TileTitle(stringResource(R.string.mp_use_exact_title))
            }
        }
        if (roms.isNotEmpty()) {
            LazyColumn(Modifier.heightIn(max = 256.dp)) {
                itemsIndexed(roms, key = { _, rom -> rom.uri.toString() }) { index, rom ->
                    MenuTile(
                        onClick = { onPick(rom) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .then(if (index == 0) Modifier.focusRequester(focus) else Modifier),
                        selected = rom.uri == selected?.uri,
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                            TileTitle(rom.config.customName ?: rom.name, size = 15.sp)
                            val id = rom.cartridge
                            if (id != null) {
                                val region = when (id.gameCode.lastOrNull()) {
                                    'E', 'O' -> R.string.mp_rom_region_english
                                    'P' -> R.string.mp_rom_region_europe
                                    'J' -> R.string.mp_rom_region_japanese
                                    'K' -> R.string.mp_rom_region_korean
                                    'S' -> R.string.mp_rom_region_spanish
                                    'D' -> R.string.mp_rom_region_german
                                    'F' -> R.string.mp_rom_region_french
                                    'I' -> R.string.mp_rom_region_italian
                                    else -> null
                                }
                                val edition = stringResource(R.string.mp_rom_edition, id.gameCode, id.revision)
                                Mono(if (region == null) edition else "${stringResource(region)} · $edition", lines = 2)
                            }
                            if (rom.fileName.isNotBlank()) Mono(rom.fileName, spacing = 0.sp)
                        }
                    }
                }
            }
        }
        MenuTile(onDismiss, Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .then(if (roms.isEmpty()) Modifier.focusRequester(focus) else Modifier)) {
            TileTitle(stringResource(R.string.cancel))
        }
    }
}
