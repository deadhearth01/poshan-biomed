@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.teamposhan.biomed.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamposhan.biomed.R
import com.teamposhan.biomed.data.remote.Login
import com.teamposhan.biomed.data.remote.LoginProblem
import com.teamposhan.biomed.data.remote.LoginState
import com.teamposhan.biomed.text.tr
import com.teamposhan.biomed.ui.components.Badge
import com.teamposhan.biomed.ui.components.Figures
import com.teamposhan.biomed.ui.components.PoshanPrimaryButton
import com.teamposhan.biomed.ui.components.PrefetchArt
import com.teamposhan.biomed.ui.components.rememberTurn
import com.teamposhan.biomed.ui.haptics.rememberAppHaptics
import kotlinx.coroutines.delay

/** 98765 43210, the way it is said aloud. */
internal fun spaced(number: String) = if (number.length > 5) number.take(5) + " " + number.drop(5) else number

/** Ten digits, and every mobile number in India begins with 6, 7, 8 or 9. */
internal fun looksLikeMobile(number: String) = number.length == 10 && number[0] in '6'..'9'

/**
 * A page of the first run: the people on their turning shape, and under them what has to be done.
 * The people make room when the keyboard opens or the letters are set large, and stand beside
 * the text when the phone is turned.
 *
 * @param footer stays in sight while the rest is moved up and down
 */
@Composable
internal fun PeoplePage(
    @DrawableRes art: Int,
    ground: Color,
    badges: List<Badge>,
    onBack: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (maxWidth > maxHeight) Row(Modifier.fillMaxSize()) {
                People(art, ground, badges, Modifier.weight(0.8f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight().padding(end = 24.dp)) {
                    TopRow(onBack, null)
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) { content() }
                    if (footer != null) Column(Modifier.padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { footer() }
                }
            } else Column(Modifier.fillMaxSize()) {
                TopRow(onBack, null)
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val high = maxHeight
                    Column(Modifier.fillMaxSize()) {
                        People(art, ground, badges, Modifier.weight(1f).fillMaxWidth())
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = high).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) { content() }
                    }
                }
                if (footer != null) Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { footer() }
            }
        }
    }
}

/** As large as the room allows; without badges when small, and nobody at all when there is no room. */
@Composable
internal fun People(@DrawableRes art: Int, ground: Color, badges: List<Badge>, modifier: Modifier) = BoxWithConstraints(modifier, Alignment.Center) {
    val across = maxWidth - 24.dp
    val side = minOf(maxWidth * 1.14f, maxHeight)
    if (side < 96.dp) return@BoxWithConstraints
    val turn = rememberTurn()
    Box(Modifier.requiredSize(side).graphicsLayer { rotationZ = turn.value }.background(ground, MaterialShapes.Cookie9Sided.toShape()))
    Figures(art, if (side > 200.dp) badges else emptyList(), side, across, share = 0.72f)
}

@Composable
internal fun Title(text: String) =
    Text(text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)

@Composable
internal fun Under(text: String) =
    Text(text, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

/** What went wrong, where it went wrong, and read aloud when it appears. */
@Composable
private fun Trouble(text: String?) = AnimatedVisibility(text != null) {
    var last by remember { mutableStateOf("") }
    if (text != null) last = text
    Text(
        last, Modifier.fillMaxWidth().padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center,
    )
}

@Composable
internal fun QuietButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val haptics = rememberAppHaptics()
    TextButton(onClick = { haptics.tick(); onClick() }, Modifier.heightIn(min = 48.dp), enabled = enabled) { Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
}

/** A ground for the people, by day and by night. */
@Composable
internal fun ground(light: Long, night: Long) = Color(if (MaterialTheme.colorScheme.background.luminance() < 0.5f) night else light)

// ------------------------------------------------------------------- the number

/**
 * @param canLogIn whether there is a server at all; without one the number is only kept here
 * @param later opened from Home by somebody already using the app
 * @param onWithout goes on without logging in, with the number if one was typed
 */
@Composable
fun NumberScreen(
    login: LoginState,
    online: Boolean,
    canLogIn: Boolean,
    later: Boolean = false,
    onBack: () -> Unit = {},
    onSend: (String) -> Unit = {},
    onTyping: () -> Unit = {},
    onOtherPhone: (String) -> Unit = {},
    onWithout: (String) -> Unit = {},
) {
    var number by rememberSaveable { mutableStateOf(login.phone) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var without by rememberSaveable { mutableStateOf(false) }
    val sms = canLogIn && online
    PrefetchArt(R.drawable.login_number, R.drawable.login_code, R.drawable.setup_privacy)

    val c = MaterialTheme.colorScheme
    val badges = listOf(
        Badge(Icons.Filled.Phone, 0.03f, 0.03f, 56.dp, MaterialShapes.Cookie9Sided, c.primary, c.onPrimary),
        if (canLogIn && !online) Badge(Icons.Filled.CloudOff, 0.95f, 0.10f, 54.dp, MaterialShapes.Cookie7Sided, Sky, Color.White)
        else Badge(Icons.Filled.Sms, 0.95f, 0.10f, 54.dp, MaterialShapes.Clover4Leaf, Violet, Color.White),
        Badge(Icons.Filled.Lock, 1.00f, 0.46f, 46.dp, MaterialShapes.Sunny, Marigold, MarigoldInk),
    )
    val focus = LocalFocusManager.current
    fun go() {
        checked = true
        when {
            // The keyboard goes, so that the answer and the way round it can both be seen.
            looksLikeMobile(number) -> { focus.clearFocus(); if (sms) onSend(number) else onWithout(number) }
            number.isEmpty() && !sms -> onWithout("")
        }
    }
    val trouble = when {
        checked && number.isEmpty() && sms -> tr("Please type your mobile number.")
        checked && number.isNotEmpty() && number.length < 10 -> tr("A mobile number has 10 digits. Please look again.")
        checked && number.length == 10 && !looksLikeMobile(number) -> tr("This does not look like a mobile number. Please look again.")
        login.problem == LoginProblem.TOO_MANY -> tr("Too many tries. Please wait a little, or go on without a number.")
        login.problem == LoginProblem.NO_INTERNET -> tr("The internet is too weak just now. Try again, or go on without a number.")
        login.problem != null -> tr("The SMS could not be sent. Go on without a number and log in later.")
        else -> null
    }

    PeoplePage(R.drawable.login_number, c.primaryContainer, badges, onBack) {
        Title(tr("Your mobile number"))
        Under(
            when {
                sms -> tr("We send you an SMS to check that it is yours.")
                canLogIn -> tr("There is no internet right now. You can use everything, and log in later.")
                else -> tr("It stays on this phone. You can leave it out.")
            },
        )
        Spacer(Modifier.height(20.dp))
        NumberField(number, wrong = trouble != null, onDone = ::go) { number = it; checked = false; onTyping() }
        Trouble(trouble)
        Spacer(Modifier.height(18.dp))
        PoshanPrimaryButton(
            if (login.busy) tr("Sending…") else if (sms) tr("Send SMS") else tr("Continue"), enabled = !login.busy,
            icon = if (sms) Icons.Filled.Sms else Icons.AutoMirrored.Filled.ArrowForward, onClick = ::go,
        )
        // The way round an SMS that does not come, for somebody who has the app elsewhere.
        if (sms && login.problem != null && looksLikeMobile(number)) QuietButton(tr("I have Poshan on another phone")) { onOtherPhone(number) }
        if (sms && !later) QuietButton(tr("Continue without a number")) { without = true }
    }
    if (without) LaterSheet(onDismiss = { without = false }) { without = false; onWithout(if (looksLikeMobile(number)) number else "") }
}

/** The number in large digits, with a tick when it is complete. */
@Composable
private fun NumberField(number: String, wrong: Boolean, onDone: () -> Unit, onChange: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    val corner by animateDpAsState(if (focused) 36.dp else 24.dp, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "corner")
    val line by animateColorAsState(if (wrong) c.error else if (focused) c.primary else c.outlineVariant, label = "line")
    val style = MaterialTheme.typography.headlineSmall.copy(color = c.onSurface, fontWeight = FontWeight.SemiBold)
    val label = tr("Mobile number")
    BasicTextField(
        number, { typed -> onChange(digitsOfNumber(typed)) },
        Modifier.widthIn(max = 480.dp).fillMaxWidth().onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = label; contentType = ContentType.PhoneNumber },
        singleLine = true, textStyle = style, cursorBrush = SolidColor(c.primary), visualTransformation = Spaced,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { onDone() },
    ) { field ->
        val shape = RoundedCornerShape(corner)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).background(c.surfaceContainerHigh, shape).border(if (focused || wrong) 2.dp else 1.dp, line, shape).padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Login.COUNTRY, style = style, color = c.onSurfaceVariant)
            Box(Modifier.padding(horizontal = 14.dp).width(2.dp).height(28.dp).background(c.outlineVariant))
            Box(Modifier.weight(1f)) {
                if (number.isEmpty()) Text("98765 43210", style = style, color = c.onSurfaceVariant.copy(alpha = 0.38f))
                field()
            }
            AnimatedVisibility(looksLikeMobile(number), enter = scaleIn(spring(0.45f, Spring.StiffnessMedium)), exit = scaleOut()) {
                Box(Modifier.size(36.dp).background(c.primary, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Icon(Icons.Filled.Check, contentDescription = null, Modifier.size(22.dp), c.onPrimary) }
            }
        }
    }
}

/** Also from a pasted or filled-in "+91 98765 43210" or "098765 43210". */
internal fun digitsOfNumber(typed: String): String {
    val digits = typed.filter { it in '0'..'9' }
    return when {
        digits.length > 10 && digits.startsWith("91") -> digits.drop(2)
        digits.length > 10 && digits.startsWith("0") -> digits.drop(1)
        else -> digits
    }.take(10)
}

private val Spaced = VisualTransformation { text ->
    TransformedText(
        AnnotatedString(spaced(text.text)),
        object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = if (offset > 5) offset + 1 else offset
            override fun transformedToOriginal(offset: Int) = if (offset > 5) offset - 1 else offset
        },
    )
}

/** What going on without a number means, before it is done. */
@Composable
private fun LaterSheet(onDismiss: () -> Unit, onGo: () -> Unit) = ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Title(tr("You can log in later"))
        Spacer(Modifier.height(20.dp))
        val c = MaterialTheme.colorScheme
        Fact(Icons.Filled.CloudOff, Sky, Color.White, tr("Everything works without internet."))
        Fact(Icons.Filled.Phone, c.primary, c.onPrimary, tr("When you have internet, log in with your mobile number."))
        Fact(Icons.Filled.Save, Marigold, MarigoldInk, tr("All that you have written until then is saved with your number."))
        Spacer(Modifier.height(8.dp))
        PoshanPrimaryButton(tr("OK, continue"), icon = Icons.Filled.Check, onClick = onGo)
        QuietButton(tr("Go back"), onClick = onDismiss)
    }
}

@Composable
internal fun Fact(icon: ImageVector, ground: Color, ink: Color, text: String) = Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(48.dp).background(ground, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Icon(icon, contentDescription = null, Modifier.size(24.dp), ink) }
    Spacer(Modifier.width(16.dp))
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

// ------------------------------------------------------------------- the code

/**
 * @param fromPhone the code of another phone of the same person is typed, not the one from the SMS
 * @param onOther changes between the two
 * @param onLater goes on without logging in, for somebody whose SMS does not come
 */
@Composable
fun CodeScreen(
    login: LoginState,
    onBack: () -> Unit = {},
    onCode: (String) -> Unit = {},
    onAgain: () -> Unit = {},
    fromPhone: Boolean = false,
    onOther: () -> Unit = {},
    onTyping: () -> Unit = {},
    onLater: () -> Unit = {},
    onDone: () -> Unit = {},
    now: () -> Long = System::currentTimeMillis,
) {
    var code by rememberSaveable { mutableStateOf("") }
    val haptics = rememberAppHaptics()
    LaunchedEffect(login.loggedIn, login.ticket) {
        if (login.loggedIn != null && login.ticket == null) { haptics.success(); onDone() }
    }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(login.problem) {
        if (login.problem != null) {
            haptics.reject()
            if (login.problem == LoginProblem.WRONG_CODE) { shake.snapTo(1f); shake.animateTo(0f, spring(0.18f, Spring.StiffnessMedium)) }
        }
    }
    var left by remember { mutableLongStateOf(1L) }
    LaunchedEffect(login.sentAt) {
        while (true) {
            left = ((login.sentAt + Login.AGAIN_MS - now()).coerceIn(0, Login.AGAIN_MS) + 999) / 1000
            if (left == 0L) break
            delay(500)
        }
    }

    val c = MaterialTheme.colorScheme
    val badges = listOf(
        Badge(Icons.AutoMirrored.Filled.Chat, 0.05f, 0.14f, 58.dp, MaterialShapes.Cookie9Sided, Violet, Color.White),
        Badge(Icons.Filled.Check, 0.97f, 0.16f, 50.dp, MaterialShapes.Cookie7Sided, c.primary, c.onPrimary),
        Badge(Icons.Filled.Star, 0.99f, 0.62f, 44.dp, MaterialShapes.Sunny, Marigold, MarigoldInk),
    )
    PeoplePage(R.drawable.login_code, ground(0xFFDDD8FA, 0xFF2F2A5E), badges, onBack) {
        Title(if (fromPhone) tr("Look at your other phone") else tr("Type the 6 numbers"))
        Under(
            if (fromPhone) tr("Open Poshan there, touch your profile, then \"Your code\". Type the numbers here.")
            else tr("We sent them by SMS to {0}.", Login.COUNTRY + " " + spaced(login.phone)),
        )
        Spacer(Modifier.height(20.dp))
        CodeField(
            code, wrong = login.problem == LoginProblem.WRONG_CODE, enabled = !login.busy,
            Modifier.graphicsLayer { translationX = shake.value * 18.dp.toPx() },
        ) { typed ->
            if (typed != code) {
                code = typed
                onTyping()
                // The last digit is the answer; nobody has to look for a button after it.
                if (typed.length == CODE_LENGTH) onCode(typed)
            }
        }
        Trouble(
            when (login.problem) {
                null -> null
                LoginProblem.WRONG_CODE -> tr("These numbers are not right. Please look again.")
                LoginProblem.TOO_MANY -> tr("Too many tries. Please wait a little, or log in later.")
                LoginProblem.NO_INTERNET -> tr("The internet is too weak just now. Please try again.")
                LoginProblem.NOT_POSSIBLE -> tr("This did not work. Please try again, or log in later.")
            },
        )
        Spacer(Modifier.height(18.dp))
        PoshanPrimaryButton(if (login.busy) tr("Checking…") else tr("Continue"), enabled = !login.busy && code.length == CODE_LENGTH, icon = Icons.Filled.Check) { onCode(code) }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            if (fromPhone) QuietButton(tr("Send me an SMS"), onClick = onOther)
            else QuietButton(if (left > 0) tr("Send again in {0}", left) else tr("Send again"), enabled = left == 0L && !login.busy) { code = ""; onAgain() }
            QuietButton(tr("Log in later"), onClick = onLater)
        }
        if (!fromPhone) QuietButton(tr("I have Poshan on another phone"), onClick = onOther)
    }
}

private const val CODE_LENGTH = 6

/** Six places over one text field, so that pasting, deleting and filling in from the SMS work. */
@Composable
private fun CodeField(code: String, wrong: Boolean, enabled: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val label = tr("The 6 numbers from the SMS")
    BasicTextField(
        code, { typed -> onChange(typed.filter { it in '0'..'9' }.take(CODE_LENGTH)) },
        modifier.widthIn(max = 420.dp).fillMaxWidth().onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = label; contentType = ContentType.SmsOtpCode },
        enabled = enabled, singleLine = true, cursorBrush = SolidColor(Color.Transparent), textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.Transparent),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
    ) { field ->
        Box(Modifier.fillMaxWidth()) {
            // Laid out and invisible: it takes the touches and the keyboard.
            Box(Modifier.matchParentSize()) { field() }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                repeat(CODE_LENGTH) { i -> Place(code.getOrNull(i), next = focused && i == code.length, wrong, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Place(digit: Char?, next: Boolean, wrong: Boolean, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val bounce = spring<androidx.compose.ui.unit.Dp>(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)
    val corner by animateDpAsState(if (digit != null) 26.dp else 14.dp, bounce, label = "corner")
    val ground by animateColorAsState(if (wrong) c.errorContainer else if (digit != null) c.primaryContainer else c.surfaceContainerHigh, label = "ground")
    val ink = if (wrong) c.onErrorContainer else c.onPrimaryContainer
    val size by animateFloatAsState(if (digit != null) 1f else 0.4f, spring(0.5f, Spring.StiffnessMedium), label = "size")
    val shape = RoundedCornerShape(corner)
    Box(modifier.height(64.dp).background(ground, shape).border(2.dp, if (wrong) c.error else if (next) c.primary else Color.Transparent, shape), Alignment.Center) {
        if (digit != null) Text(digit.toString(), Modifier.graphicsLayer { scaleX = size; scaleY = size }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = ink)
    }
}
