package com.gravol.hermesclone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gravol.hermesclone.model.*
import com.gravol.hermesclone.state.AppViewModel

@Composable
internal fun AppearanceSettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val st by vm.state.collectAsStateWithLifecycle()
    val cp = st.clonePrefs
    val palette = LocalAppPalette.current
    var editing by remember { mutableStateOf<String?>(null) }
    var reset by remember { mutableStateOf(false) }
    var saveOpen by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<SavedTheme?>(null) }
    var deleteTarget by remember { mutableStateOf<SavedTheme?>(null) }
    val custom = themeOverrides(if (palette.dark) cp.darkColors else cp.lightColors)
    SettingsSubScreenScaffold("Look & Feel", onBack) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            SubSectionHeader("Appearance")
            AppearanceChoices(listOf("System", "Light", "Dark"), cp.appearance) { vm.setClonePref("appearance", it) }
            Text("Editing the ${if (palette.dark) "dark" else "light"} palette · changes apply immediately",
                color = HmTextMuted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
            SubSectionHeader("Live chat preview")
            ChatThemePreview()
            val contrast = themeContrast(palette.text, palette.background)
            val bubbleContrast = themeContrast(palette.text, palette.bubble)
            if (contrast < 4.5 || bubbleContrast < 4.5) Text(
                "Low contrast: text/background ${"%.1f".format(contrast)}:1, text/bubble ${"%.1f".format(bubbleContrast)}:1. Aim for 4.5:1.",
                color = HmDanger, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Baseline preset", color = HmTextMuted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.resetAppearance(officialDark = true) }) { Text("Official") }
            }
            SubSectionHeader("Accent")
            SettingCard {
                listOf("Hermes", "Blue", "Indigo", "Teal", "Green", "Yellow", "Orange", "Red", "Pink")
                    .chunked(5).forEachIndexed { rowIndex, names ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            names.forEachIndexed { i, name ->
                                val index = rowIndex * 5 + i
                                Column(Modifier.weight(1f).clickable {
                                    vm.setClonePref("accent", index)
                                    vm.setAppearanceColor(palette.dark, "accent", null)
                                }.semantics { contentDescription = "Accent $name" }, horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(32.dp).clip(CircleShape).background(Color(appearanceAccents[index]))
                                        .border(if (cp.accent == index && "accent" !in custom) 3.dp else 1.dp,
                                            if (cp.accent == index && "accent" !in custom) HmTextPrimary else HmBorder, CircleShape))
                                    Text(name, color = HmTextMuted, fontSize = 10.sp)
                                }
                            }
                            repeat(5 - names.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
            }
            SubSectionHeader("Background preset")
            AppearanceChoices(if (palette.dark) listOf("Midnight", "Black", "Gray") else listOf("White", "Paper White"),
                if (palette.dark) cp.darkBg else cp.lightBg) {
                vm.setClonePref(if (palette.dark) "dark_bg" else "light_bg", it)
                vm.setAppearanceColor(palette.dark, "background", null)
            }
            SubSectionHeader("Custom colors")
            Text("Light and dark overrides are kept separately. Tap a color to edit its hex value.",
                color = HmTextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
            SettingCard {
                appearanceRoles.entries.forEachIndexed { index, (key, label) ->
                    if (index > 0) SettingDivider()
                    Row(Modifier.fillMaxWidth().clickable { editing = key }
                        .semantics { contentDescription = "Edit $label color" }
                        .padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(Color(palette.role(key)))
                            .border(1.dp, HmTextMuted, CircleShape))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(label, color = HmTextPrimary, fontSize = 16.sp)
                            if (key in custom) Text("Custom", color = HmTextMuted, fontSize = 11.sp)
                        }
                        Text(themeHex(palette.role(key)), color = HmTextMuted, fontSize = 13.sp)
                    }
                }
            }
            SubSectionHeader("Typeface")
            AppearanceChoices(listOf("Rounded", "System", "Serif", "Mono"), cp.typeface) { vm.setClonePref("typeface", it) }
            SubSectionHeader("Text size")
            SettingCard {
                Text("${(appearanceScale(cp.textSize) * 100).toInt()}% · scales the app without changing Android settings",
                    color = HmTextMuted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                Slider(value = if (cp.textSize.isFinite()) cp.textSize.coerceIn(0f, 1f) else 0.5f,
                    onValueChange = { vm.setClonePref("text_size", it) }, steps = 5,
                    modifier = Modifier.padding(horizontal = 16.dp).semantics { contentDescription = "App text size" })
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("85%", color = HmTextMuted, fontSize = 11.sp)
                    TextButton(onClick = { vm.setClonePref("text_size", 0.5f) }) { Text("100%") }
                    Text("115%", color = HmTextMuted, fontSize = 11.sp)
                }
            }
            SubSectionHeader("Saved themes")
            Text("Save the complete appearance setup (mode, palettes, accent, backgrounds, typeface, text size). " +
                "Tap a theme to apply it. Themes stay on this device only.",
                color = HmTextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
            SettingCard {
                visibleThemes(st.savedThemes).forEachIndexed { index, theme ->
                    if (index > 0) SettingDivider()
                    val swatchDark = isDarkAppearance(theme.snapshot.appearance, palette.dark)
                    val sp = resolvePalette(swatchDark, theme.snapshot.accent,
                        if (swatchDark) theme.snapshot.darkBg else theme.snapshot.lightBg,
                        if (swatchDark) theme.snapshot.darkColors else theme.snapshot.lightColors)
                    Row(Modifier.fillMaxWidth().clickable { vm.applyTheme(theme.id) }
                        .semantics { contentDescription = "Apply theme ${theme.name}" }
                        .padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(Color(sp.background))
                            .border(1.dp, HmBorder, CircleShape)) {
                            Box(Modifier.align(Alignment.BottomEnd).padding(3.dp).size(12.dp)
                                .clip(CircleShape).background(Color(sp.accent)).border(1.dp, HmBorder, CircleShape))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(theme.name, color = HmTextPrimary, fontSize = 16.sp)
                            Text(if (theme.builtIn) "Built-in · read-only" else "Saved on this device",
                                color = HmTextMuted, fontSize = 11.sp)
                        }
                        if (!theme.builtIn) {
                            IconButton(onClick = { renameTarget = theme },
                                modifier = Modifier.semantics { contentDescription = "Rename theme ${theme.name}" }) {
                                Icon(Icons.Outlined.Edit, null, tint = HmTextMuted)
                            }
                            IconButton(onClick = { deleteTarget = theme },
                                modifier = Modifier.semantics { contentDescription = "Delete theme ${theme.name}" }) {
                                Icon(Icons.Outlined.Delete, null, tint = HmDanger)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { saveOpen = true }, modifier = Modifier.fillMaxWidth()
                .semantics { contentDescription = "Save appearance theme" }) { Text("Save current appearance") }
            Spacer(Modifier.height(18.dp))
            Button(onClick = { reset = true }, modifier = Modifier.fillMaxWidth()) { Text("Reset appearance") }
            Text("Appearance is stored only on this device. Reset does not change chats, gateways or other settings.",
                color = HmTextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
    editing?.let { role ->
        AppearanceColorDialog(role, palette, onDismiss = { editing = null },
            onApply = { vm.setAppearanceColor(palette.dark, role, it); editing = null },
            onDefault = { vm.setAppearanceColor(palette.dark, role, null); editing = null })
    }
    if (reset) AlertDialog(onDismissRequest = { reset = false }, title = { Text("Reset appearance?") },
        text = { Text("Restore System mode, default palettes, Rounded typeface and 100% text size. Chats and connections stay unchanged.") },
        confirmButton = { TextButton(onClick = { vm.resetAppearance(); reset = false }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { reset = false }) { Text("Cancel") } })
    if (saveOpen) ThemeNameDialog("Save theme", "", onDismiss = { saveOpen = false },
        onSubmit = { err: String? -> if (err == null) { saveOpen = false }; err }) { vm.saveTheme(it) }
    renameTarget?.let { target ->
        ThemeNameDialog("Rename theme", target.name, onDismiss = { renameTarget = null },
            onSubmit = { err: String? -> if (err == null) { renameTarget = null }; err }) { vm.renameTheme(target.id, it) }
    }
    deleteTarget?.let { target ->
        AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Delete theme?") },
            text = { Text("\u201C${target.name}\u201D will be removed from this device. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { vm.deleteTheme(target.id); deleteTarget = null }) {
                Text("Delete", color = HmDanger) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } })
    }
}

/** Shared save/rename dialog: keeps itself open with an inline error when the VM rejects the name. */
@Composable
private fun ThemeNameDialog(title: String, initial: String, onDismiss: () -> Unit,
    onSubmit: (String?) -> String?, submit: (String) -> String?) {
    var draft by remember(title, initial) { mutableStateOf(initial) }
    var error by remember(title, initial) { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = draft, onValueChange = { draft = it; error = null },
                    singleLine = true, isError = error != null, label = { Text("Theme name") },
                    supportingText = { Text(error ?: "Names must be unique on this device") })
            }
        },
        confirmButton = { TextButton(onClick = { error = onSubmit(submit(draft)) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun AppearanceChoices(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(HmSheetSurface)
        .border(1.dp, HmCardBorder, RoundedCornerShape(18.dp)).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { index, label ->
            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                .background(if (selected == index) HmRowHighlight else Color.Transparent)
                .clickable { onSelect(index) }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (selected == index) HmLiveBlue else HmTextPrimary, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun ChatThemePreview() {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(HmBackground)
        .border(1.dp, HmCardBorder, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Preview · not a conversation", color = HmTextMuted, fontSize = 11.sp)
        Text("Hermex", color = HmTextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text("Make this space your own.", color = HmTextPrimary, fontSize = 17.sp, lineHeight = 24.sp)
        Box(Modifier.align(Alignment.End).clip(RoundedCornerShape(20.dp)).background(HmUserBubble)
            .padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("A little more color.", color = HmTextPrimary, fontSize = 17.sp)
        }
        Text("Links and actions", color = HmLiveBlue, fontSize = 14.sp)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(HmSurface).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Add, null, tint = HmTextPrimary, modifier = Modifier.size(20.dp))
            Text("Message…", color = HmTextMuted, fontSize = 15.sp,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            Box(Modifier.size(32.dp).clip(CircleShape).background(HmLiveBlue), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Send, null, tint = HmOnAccent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun AppearanceColorDialog(role: String, palette: AppPalette, onDismiss: () -> Unit,
    onApply: (String) -> Unit, onDefault: () -> Unit) {
    var draft by remember(role) { mutableStateOf(themeHex(palette.role(role))) }
    val parsed = parseThemeColor(draft)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("${appearanceRoles[role]} color") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = draft, onValueChange = { draft = it }, singleLine = true,
                    label = { Text("Hex color") }, isError = parsed == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    supportingText = { Text(if (parsed == null) "Use six hex digits, e.g. #447CFF" else "Opaque RGB · alpha is not supported") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("#447CFF", "#8B5CF6", "#30B8A0", "#E99A32", "#E45B9A", "#242438").forEach { hex ->
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Color(parseThemeColor(hex)!!))
                            .clickable { draft = hex }.semantics { contentDescription = "Color $hex" })
                    }
                }
                CompositionLocalProvider(LocalAppPalette provides palette.overridden(mapOf(role to draft))) {
                    ChatThemePreview()
                }
                TextButton(onClick = onDefault) { Text("Use default") }
            }
        },
        confirmButton = { TextButton(enabled = parsed != null, onClick = { onApply(themeHex(parsed!!)) }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
