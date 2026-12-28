@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.teamposhan.biomed.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.model.DomainStatus
import com.teamposhan.biomed.data.model.ResponseType
import com.teamposhan.biomed.data.model.RiskBand
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import com.teamposhan.biomed.ui.theme.FieldCorner
import com.teamposhan.biomed.ui.theme.riskColors

// ---------------------------------------------------------------------------
// Scaffolds
// ---------------------------------------------------------------------------

/**
 * The frame of a page.
 *
 * The title is the page's heading: large while there is room, one line once the page scrolls.
 * Pages used to carry a small title in the bar and the same words again in large type below.
 *
 * @param subtitle who or what the page is about
 * @param compact a one-line bar from the start, for a page that is itself one thing, like a question
 */
@Composable
fun PoshanScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    compact: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    // A phone on its side has no height to give to a heading.
    val oneLine = compact || LocalConfiguration.current.screenHeightDp < 520
    val scroll = if (oneLine) TopAppBarDefaults.pinnedScrollBehavior() else TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    // Tints the bar once content slides under it, so the two never run together.
    val colours = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.background,
        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
    // In line with what is below, which starts at 20.
    val inset = Modifier.padding(start = if (onBack == null || !oneLine) 4.dp else 0.dp)
    val name: @Composable () -> Unit = { Text(title, inset, maxLines = if (oneLine) 1 else 2, overflow = TextOverflow.Ellipsis) }
    val about: (@Composable () -> Unit)? = subtitle?.let { { Text(it, inset, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
    val back: @Composable () -> Unit = {
        if (onBack != null) {
            FilledTonalIconButton(onClick = onBack, shapes = IconButtonDefaults.shapes(), modifier = Modifier.padding(start = 8.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"))
            }
        }
    }
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            if (oneLine) {
                TopAppBar(title = name, navigationIcon = back, actions = actions, colors = colours, scrollBehavior = scroll)
            } else {
                MediumFlexibleTopAppBar(title = name, subtitle = about, navigationIcon = back, actions = actions, colors = colours, scrollBehavior = scroll)
            }
        },
        bottomBar = bottomBar,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        content = content,
    )
}

/** The scrolling part of a page: its margins, and a little air under the title. */
@Composable
fun Modifier.pageScroll(): Modifier = verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 10.dp)

/** Full-bleed screen that respects system bars — use for screens without a top bar. */
@Composable
fun PoshanSurface(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            content = content,
        )
    }
}

// ---------------------------------------------------------------------------
// Buttons. The corners tighten under the finger and spring back: that is the component's own
// Expressive behaviour, with Material's sizes for text, icon and padding at this height.
// ---------------------------------------------------------------------------

private val ButtonHeight = ButtonDefaults.MediumContainerHeight

@Composable
private fun RowScope.ButtonLabel(text: String, icon: ImageVector?) {
    if (icon != null) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(ButtonHeight)))
        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(ButtonHeight)))
    }
    // Centred, because a long Telugu label wraps and would otherwise sit to one side.
    Text(text, style = ButtonDefaults.textStyleFor(ButtonHeight), textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
}

@Composable
fun PoshanPrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    Button(
        onClick = { haptics.confirm(); onClick() },
        shapes = ButtonDefaults.shapesFor(ButtonHeight),
        modifier = modifier.fillMaxWidth().heightIn(min = ButtonHeight),
        enabled = enabled,
        contentPadding = ButtonDefaults.contentPaddingFor(ButtonHeight),
    ) { ButtonLabel(text, icon) }
}

@Composable
fun PoshanTonalButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    FilledTonalButton(
        onClick = { haptics.click(); onClick() },
        shapes = ButtonDefaults.shapesFor(ButtonHeight),
        modifier = modifier.fillMaxWidth().heightIn(min = ButtonHeight),
        enabled = enabled,
        contentPadding = ButtonDefaults.contentPaddingFor(ButtonHeight),
    ) { ButtonLabel(text, icon) }
}

@Composable
fun PoshanOutlinedButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    OutlinedButton(
        onClick = { haptics.tick(); onClick() },
        shapes = ButtonDefaults.shapesFor(ButtonHeight),
        modifier = modifier.fillMaxWidth().heightIn(min = ButtonHeight),
        enabled = enabled,
        contentPadding = ButtonDefaults.contentPaddingFor(ButtonHeight),
    ) { ButtonLabel(text, icon) }
}

/**
 * The buttons at the foot of a page: under one another on a phone held upright, side by side
 * when there is width for it. Stacked on a phone lying on its side they hid most of the page.
 */
@Composable
fun Actions(content: @Composable () -> Unit) = Layout(content, Modifier.fillMaxWidth().padding(20.dp)) { buttons, space ->
    val gap = 10.dp.roundToPx()
    val beside = buttons.size > 1 && space.maxWidth >= 560.dp.roundToPx()
    val width = if (beside) (space.maxWidth - gap * (buttons.size - 1)) / buttons.size else space.maxWidth
    val placed = buttons.map { it.measure(Constraints(minWidth = width, maxWidth = width)) }
    val height = if (beside) placed.maxOf { it.height } else placed.sumOf { it.height } + gap * (placed.size - 1).coerceAtLeast(0)
    layout(space.maxWidth, height) {
        var at = 0
        for (button in placed) if (beside) { button.placeRelative(at, (height - button.height) / 2); at += width + gap } else { button.placeRelative(0, at); at += button.height + gap }
    }
}

// ---------------------------------------------------------------------------
// Answers: one segmented group, used by every questionnaire
// ---------------------------------------------------------------------------

/**
 * Yes, maybe, no and not sure, as one connected group whose chosen row changes shape.
 *
 * The three questionnaires each drew their own version of this, which is why the same four
 * answers looked and behaved differently from one module to the next.
 *
 * @param yesIsGood false when "yes" means a worry is present, which swaps the colours
 */
@Composable
fun AnswerChoices(
    selected: ResponseType?,
    yesIsGood: Boolean = true,
    modifier: Modifier = Modifier,
    onChoose: (ResponseType) -> Unit,
) {
    val haptics = rememberAppHaptics()
    val c = riskColors
    val options = listOf(
        AnswerOption(ResponseType.YES_OBSERVED, R.string.response_yes, Icons.Filled.Check, if (yesIsGood) c.low else c.review),
        AnswerOption(ResponseType.MAYBE, R.string.response_maybe, Icons.Filled.Remove, c.monitor),
        AnswerOption(ResponseType.NOT_YET, R.string.response_no, Icons.Filled.Close, if (yesIsGood) c.review else c.low),
        AnswerOption(ResponseType.NOT_SURE, R.string.response_not_sure, Icons.AutoMirrored.Filled.HelpOutline, c.priority),
    )
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        options.forEachIndexed { i, option ->
            SegmentedListItem(
                selected = selected == option.answer,
                onClick = {
                    if (option.answer == ResponseType.NOT_SURE) haptics.reject() else haptics.click()
                    onChoose(option.answer)
                },
                shapes = ListItemDefaults.segmentedShapes(i, options.size),
                modifier = Modifier.heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
                leadingContent = {
                    Box(Modifier.size(32.dp).background(option.colour.copy(alpha = 0.16f), CircleShape), Alignment.Center) {
                        Icon(option.icon, contentDescription = null, tint = option.colour, modifier = Modifier.size(18.dp))
                    }
                },
                trailingContent = {
                    if (selected == option.answer) Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = option.colour)
                },
                colors = ListItemDefaults.segmentedColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    selectedContainerColor = option.colour.copy(alpha = 0.20f).compositeOver(MaterialTheme.colorScheme.surface),
                    selectedContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) { Text(stringResource(option.label), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** A few short options side by side, joined into one: Material's connected button group. */
@Composable
fun <T> Choices(options: List<Pair<T, String>>, selected: T?, modifier: Modifier = Modifier, onChoose: (T) -> Unit) {
    val haptics = rememberAppHaptics()
    Row(modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, (value, label) ->
            ToggleButton(
                checked = value == selected,
                onCheckedChange = { haptics.click(); onChoose(value) },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
            ) { Text(label, textAlign = TextAlign.Center) }
        }
    }
}

/** A few longer options below one another, for when the words need the width. */
@Composable
fun <T> PickOne(options: List<Triple<T, String, Color>>, selected: T?, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    val haptics = rememberAppHaptics()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        options.forEachIndexed { i, (value, label, colour) ->
            SegmentedListItem(
                selected = value == selected,
                onClick = { haptics.click(); onPick(value) },
                shapes = ListItemDefaults.segmentedShapes(i, options.size),
                trailingContent = { if (value == selected) Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = colour) },
                colors = ListItemDefaults.segmentedColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    selectedContainerColor = colour.copy(alpha = 0.20f).compositeOver(MaterialTheme.colorScheme.surface),
                    selectedContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) { Text(label, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

private class AnswerOption(val answer: ResponseType, val label: Int, val icon: ImageVector, val colour: Color)

// ---------------------------------------------------------------------------
// Inputs — rounded corners everywhere
// ---------------------------------------------------------------------------

@Composable
fun PoshanTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    prefix: String? = null,
    suffix: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    shape: Shape = FieldCorner,
    filter: ((String) -> String)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> onValueChange(filter?.invoke(input) ?: input) },
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        isError = isError,
        enabled = enabled,
        shape = shape,
        prefix = prefix?.let { { Text(it) } },
        suffix = suffix?.let { { Text(it) } },
        leadingIcon = leadingIcon?.let { { Icon(it, contentDescription = null) } },
        supportingText = supportingText?.let { { Text(it) } },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
    )
}

/**
 * A [PoshanTextField]-styled dropdown for fields whose answer comes from a small known set.
 * When [allowOther] is true, an "Other" entry is appended that reveals a free-text field below
 * so the picker never traps someone whose situation isn't listed. Writes the same plain string
 * a text field would have, so downstream storage/parsing is unaffected.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PoshanDropdownField(
    value: String,
    onSelect: (String) -> Unit,
    label: String,
    options: List<String>,
    modifier: Modifier = Modifier,
    allowOther: Boolean = false,
    enabled: Boolean = true,
) {
    val haptics = rememberAppHaptics()
    var expanded by remember { mutableStateOf(false) }
    val otherLabel = stringResource(R.string.other)
    // Track "Other" explicitly rather than inferring it from value each recomposition —
    // an empty custom answer must still read as "Other selected", not "nothing selected".
    var otherSelected by remember { mutableStateOf(allowOther && value.isNotEmpty() && value !in options) }
    var otherText by remember { mutableStateOf(if (otherSelected) value else "") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    )

    Column(modifier.fillMaxWidth()) {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { open -> if (enabled) { haptics.tick(); expanded = open } },
        ) {
            OutlinedTextField(
                value = if (otherSelected) otherLabel else value,
                onValueChange = {},
                readOnly = true,
                enabled = enabled,
                label = { Text(label) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled),
                shape = FieldCorner,
                colors = fieldColors,
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            haptics.tick()
                            expanded = false
                            otherSelected = false
                            onSelect(option)
                        },
                    )
                }
                if (allowOther) {
                    DropdownMenuItem(
                        text = { Text(otherLabel) },
                        onClick = {
                            haptics.tick()
                            expanded = false
                            otherSelected = true
                            onSelect(otherText)
                        },
                    )
                }
            }
        }
        if (otherSelected) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = otherText,
                onValueChange = { input -> otherText = input; onSelect(input) },
                label = { Text(stringResource(R.string.specify_other)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = enabled,
                shape = FieldCorner,
                colors = fieldColors,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Cards & chips
// ---------------------------------------------------------------------------

/** A card. One that can be pressed tightens its corners under the finger, like the buttons. */
@Composable
fun PoshanCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    container: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape: Shape? = null,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colours = CardDefaults.cardColors(containerColor = container)
    if (onClick == null) {
        Card(modifier.fillMaxWidth(), shape = shape ?: MaterialTheme.shapes.large, colors = colours) {
            Column(Modifier.padding(contentPadding), content = content)
        }
        return
    }
    val haptics = rememberAppHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 14.dp else 28.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "corner")
    Card(
        onClick = { haptics.tick(); onClick() },
        modifier = modifier.fillMaxWidth(),
        shape = shape ?: RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        colors = colours,
        interactionSource = interaction,
    ) { Column(Modifier.padding(contentPadding), content = content) }
}

@Composable
fun RiskChip(band: RiskBand, modifier: Modifier = Modifier) {
    val c = riskColors
    val (label, color) = when (band) {
        RiskBand.ON_TRACK -> tr("On track") to c.low
        RiskBand.MONITOR -> tr("Monitor") to c.monitor
        RiskBand.REVIEW -> tr("Review") to c.review
        RiskBand.PRIORITY -> tr("Priority") to c.priority
    }
    StatusChip(label, color, modifier)
}

@Composable
fun DomainChip(status: DomainStatus, modifier: Modifier = Modifier) {
    val c = riskColors
    val (label, color) = when (status) {
        DomainStatus.ON_TRACK -> tr("On track") to c.low
        DomainStatus.CONCERN -> tr("Concern") to c.monitor
        DomainStatus.DELAYED -> tr("Delayed") to c.priority
        DomainStatus.NOT_ASSESSED -> tr("Not assessed") to MaterialTheme.colorScheme.outline
    }
    StatusChip(label, color, modifier)
}

@Composable
fun StatusChip(label: String, color: Color, modifier: Modifier = Modifier) {
    val animated by animateColorAsState(color, label = "chip")
    Row(
        modifier = modifier
            .background(animated.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).background(animated, CircleShape))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = animated,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------------------
// Progress & loading
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PoshanProgress(
    value: Float,
    modifier: Modifier = Modifier,
    label: String? = null,
    showPercent: Boolean = true,
) {
    Column(modifier.fillMaxWidth()) {
        if (label != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (showPercent) {
                    Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        LinearWavyProgressIndicator(
            progress = { value.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PoshanLoader(text: String? = null, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LoadingIndicator(modifier = Modifier.size(40.dp))
        if (text != null) {
            Spacer(Modifier.height(14.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

// ---------------------------------------------------------------------------
// Stats & misc
// ---------------------------------------------------------------------------

@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    container: Color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun InfoBanner(
    text: String,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    icon: ImageVector? = null,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = contentColor)
        }
    }
}

@Composable
fun TextLink(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val haptics = rememberAppHaptics()
    TextButton(onClick = { haptics.tick(); onClick() }, enabled = enabled) { Text(text) }
}

@Composable
fun SmallIconButton(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    IconButton(onClick = { haptics.tick(); onClick() }, shapes = IconButtonDefaults.shapes()) {
        Icon(icon, contentDescription = null, tint = tint)
    }
}

// ---------------------------------------------------------------------------
// Bottom navigation
// ---------------------------------------------------------------------------

data class NavItem(val route: String, val label: String, val icon: ImageVector)

@Composable
fun PoshanBottomBar(
    items: List<NavItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
) {
    val haptics = rememberAppHaptics()
    ShortNavigationBar(windowInsets = WindowInsets.navigationBars) {
        items.forEach { item ->
            ShortNavigationBarItem(
                selected = item.route == selectedRoute,
                onClick = { haptics.tick(); onSelect(item.route) },
                icon = { Icon(item.icon, contentDescription = null) },
                label = { Text(item.label) },
            )
        }
    }
}

/** One of a connected set of rows that lead somewhere. */
class LinkRow(val icon: ImageVector, val label: String, val detail: String? = null, val onClick: () -> Unit)

/** Secondary destinations as one segmented group, instead of loose lines of text. */
@Composable
fun LinkGroup(rows: List<LinkRow>, modifier: Modifier = Modifier) {
    val haptics = rememberAppHaptics()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { i, row ->
            SegmentedListItem(
                onClick = { haptics.tick(); row.onClick() },
                shapes = ListItemDefaults.segmentedShapes(i, rows.size),
                leadingContent = { Icon(row.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                supportingContent = row.detail?.let { { Text(it) } },
                verticalAlignment = Alignment.CenterVertically,
                colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) { Text(row.label, style = MaterialTheme.typography.titleSmall) }
        }
    }
}

// ---------------------------------------------------------------------------
// Layout helpers
// ---------------------------------------------------------------------------

@Composable
fun Gap(height: Int = 12) = Spacer(Modifier.height(height.dp))

@Composable
fun HSpacer(width: Int = 12) = Spacer(Modifier.width(width.dp))

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        // Not capitals: Hindi and Telugu have none, and shouting is harder to read in English.
        text,
        modifier = modifier.padding(vertical = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}
