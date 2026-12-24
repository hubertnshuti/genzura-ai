package rw.genzura.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Colours taken from the reference design
val Cream = Color(0xFFF2EDE4)
val CardColor = Color(0xFFFAF7F1)
val Border = Color(0xFFE3DCCF)
val Orange = Color(0xFFDA5420)
val DangerFill = Color(0xFFEFD6C6)
val Ink = Color(0xFF1A1A1A)
val Grey = Color(0xFF6B6760)

@Composable
fun GenzuraApp(incomingLink: String?, onIncomingHandled: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }

    LaunchedEffect(incomingLink) {
        if (incomingLink != null) {
            tab = 0
            showSettings = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Cream)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Box(Modifier.weight(1f)) {
            when {
                showSettings -> SettingsScreen(onBack = { showSettings = false })
                tab == 0 -> CheckScreen(incomingLink, onIncomingHandled, onSettings = { showSettings = true })
                else -> HistoryScreen(onSettings = { showSettings = true })
            }
        }
        if (!showSettings) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Border))
            Row(Modifier.fillMaxWidth().background(Cream).padding(vertical = 10.dp)) {
                NavItem(t("Check", "Suzuma"), Icons.Outlined.Search, tab == 0, Modifier.weight(1f)) { tab = 0 }
                NavItem(t("History", "Amateka"), Icons.Outlined.History, tab == 1, Modifier.weight(1f)) { tab = 1 }
            }
        }
    }
}

@Composable
fun NavItem(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (selected) Ink else Grey
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = color, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

// ---------- small building blocks ----------

@Composable
fun ScreenTitle(title: String, onSettings: (() -> Unit)? = null, onBack: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = t("Back", "Subira inyuma"), tint = Ink,
                modifier = Modifier.size(28.dp).clickable(onClick = onBack)
            )
            Spacer(Modifier.width(12.dp))
        }
        Text(title, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
        if (onSettings != null) {
            val context = LocalContext.current
            Text(
                t("Kinyarwanda", "English"), color = Orange, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { Lang.switch(context) }.padding(vertical = 12.dp, horizontal = 8.dp)
            )
            Spacer(Modifier.width(10.dp))
            Icon(
                Icons.Outlined.Settings, contentDescription = t("Settings", "Igenamiterere"), tint = Ink,
                modifier = Modifier.size(28.dp).clickable(onClick = onSettings)
            )
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text.uppercase(), color = Grey, fontSize = 12.sp, letterSpacing = 1.5.sp,
        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)
    )
}

@Composable
fun Card(fill: Color = CardColor, border: Color = Border, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .background(fill, RoundedCornerShape(20.dp))
            .border(BorderStroke(1.dp, border), RoundedCornerShape(20.dp))
            .padding(20.dp),
        content = content
    )
}

@Composable
fun PillButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(if (enabled) Orange else Orange.copy(alpha = 0.4f), RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

private val CheckResult.label: String
    get() = when (verdict) {
        Verdict.SCAM -> t("Likely scam", "Irakemangwa")
        Verdict.CAUTION -> t("Be careful", "Itonde")
        Verdict.SAFE -> t("Looks safe", "Isa n'inziza")
        Verdict.OFFICIAL -> t("Official", "Nyakuri")
    }

/** Shows names in other alphabets in their real form next to the coded form. */
private fun String.shown(): String = if (contains("xn--")) "${java.net.IDN.toUnicode(this)} ($this)" else this

/** Where the link came from, in the language of the app. */
private val CheckResult.from: String
    get() = when (source) {
        "Shared" -> t("Shared", "Yoherejwe")
        "Manual" -> t("Manual", "Yanditswe")
        else -> source
    }

// ---------- Check screen ----------

@Composable
fun CheckScreen(incomingLink: String?, onIncomingHandled: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    var link by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<CheckResult?>(null) }
    var notALink by remember { mutableStateOf(false) }

    fun runCheck(source: String) {
        if (link.isBlank()) return
        val r = LinkChecker.check(context, link, source)
        result = r
        notALink = r == null
        if (r != null) Storage.addToHistory(context, r)
    }

    LaunchedEffect(incomingLink) {
        if (incomingLink != null) {
            link = incomingLink
            runCheck("Shared")
            onIncomingHandled()
        }
    }

    // show the same answer again in the new language
    LaunchedEffect(Lang.kinyarwanda) {
        result?.let { result = LinkChecker.check(context, it.url, it.source) }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        ScreenTitle(t("Check", "Suzuma"), onSettings = onSettings)
        SectionLabel(t("Link", "Linki"))
        Card {
            BasicTextField(
                value = link,
                onValueChange = { link = it; notALink = false },
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 17.sp),
                cursorBrush = SolidColor(Orange),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { runCheck("Manual") }),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { field ->
                    if (link.isEmpty()) Text(t("Paste or type a link", "Shyiramo cyangwa wandike linki"), color = Grey, fontSize = 17.sp)
                    field()
                }
            )
        }
        PillButton(t("Check link", "Suzuma linki"), enabled = link.isNotBlank()) { runCheck("Manual") }
        Spacer(Modifier.height(24.dp))

        result?.let { ResultCard(it) }

        if (notALink) {
            Card {
                Text(t("This is not a web link", "Iyi si linki y'urubuga"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(6.dp))
                Text(t("Genzura checks website addresses, for example irembo.gov.rw. File names and ordinary text are not links.", "Genzura isuzuma aderesi z'imbuga, urugero irembo.gov.rw. Amazina ya dosiye n'amagambo asanzwe si linki."),
                    color = Grey, fontSize = 15.sp, lineHeight = 21.sp)
            }
        }

        if (result == null) {
            SectionLabel(t("From WhatsApp", "Bivuye kuri WhatsApp"))
            Card {
                Text(t("Share a link to Genzura", "Ohereza linki muri Genzura"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    t(
                        "In WhatsApp, long-press the message with the link, tap Share, then choose Genzura. The answer appears here in a second.",
                        "Muri WhatsApp, kanda umwanya munini ku butumwa burimo linki, ukande Share, hanyuma uhitemo Genzura. Igisubizo gihita kiboneka hano."
                    ),
                    color = Grey, fontSize = 15.sp, lineHeight = 21.sp
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun ResultCard(r: CheckResult) {
    val scam = r.isScam
    SectionLabel(t("Result", "Igisubizo"))
    Card(fill = if (scam) DangerFill else CardColor, border = if (scam) Orange else Border) {
        Text(
            r.label.uppercase(),
            color = if (scam) Orange else Grey, fontSize = 13.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold
        )
        Text(
            "${r.riskPercent}%", color = if (scam) Orange else Ink, fontSize = 72.sp,
            fontWeight = FontWeight.Bold, lineHeight = 80.sp
        )
        Text(t("risk score for ${r.host.shown()}", "igipimo cy'ibyago kuri ${r.host.shown()}"), color = Grey, fontSize = 14.sp)
        Spacer(Modifier.height(14.dp))
        Text(
            if (scam) t("This link looks like a phishing (scam) link. Do not open it, and never enter your MoMo PIN, bank password or ID number on it.", "Iyi linki isa n'iy'abatekamutwe. Ntuyifungure, kandi ntukayandikeho PIN ya MoMo, ijambobanga rya banki cyangwa nimero y'indangamuntu.")
            else if (r.verdict == Verdict.CAUTION) t("Genzura cannot confirm this link. Open it only if you know who sent it and why, and never enter a PIN or password on it.", "Genzura ntishobora kwemeza iyi linki. Yifungure ari uko uzi uwayohereje n'impamvu yayohereje, kandi ntukayandikeho PIN cyangwa ijambobanga.")
            else if (r.verdict == Verdict.OFFICIAL) t("This is a genuine website on Genzura's verified list. Still, no company will ask for your PIN by message.", "Uru ni urubuga nyakuri ruri ku rutonde rwa Genzura. Icyakora, nta kigo kigusaba PIN mu butumwa.")
            else t("No sign of a scam was found. Still, never share your PIN or password through a link.", "Nta kimenyetso cy'uburiganya cyabonetse. Icyakora, ntugatange PIN cyangwa ijambobanga unyuze kuri linki."),
            color = Ink, fontSize = 16.sp, lineHeight = 22.sp
        )
        if (r.reasons.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            r.reasons.forEach { Text("- $it", color = Ink, fontSize = 15.sp, lineHeight = 21.sp) }
        }
    }
}

// ---------- History screen ----------

@Composable
fun HistoryScreen(onSettings: () -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf(Storage.loadHistory(context)) }
    val format = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        ScreenTitle(t("History", "Amateka"), onSettings = onSettings)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { SectionLabel(t("Entries (${items.size})", "Ibyasuzumwe (${items.size})")) }
            if (items.isNotEmpty()) {
                Text(t("Clear", "Siba"), color = Orange, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { Storage.clearHistory(context); items = emptyList() })
            }
        }
        if (items.isEmpty()) {
            Card { Text(t("Links you check will appear here.", "Linki usuzumye zizagaragara hano."), color = Grey, fontSize = 15.sp) }
        }
        LazyColumn {
            items(items) { r ->
                Card(fill = if (r.isScam) DangerFill else CardColor, border = if (r.isScam) Orange else Border) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.host.shown().ifEmpty { r.url }, color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(r.url, color = Grey, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${format.format(Date(r.time))} - ${r.from}", color = Grey, fontSize = 13.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${r.riskPercent}%", color = if (r.isScam) Orange else Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            Text(r.label.uppercase(), color = if (r.isScam) Orange else Grey,
                                fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// ---------- Settings screen ----------

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var listenerAllowed by remember { mutableStateOf(WhatsAppListener.isAllowed(context)) }
    var notificationsAllowed by remember { mutableStateOf(Notifier.canNotify(context)) }
    var protectionOn by remember { mutableStateOf(Storage.isProtectionOn(context)) }

    BackHandler(onBack = onBack)

    // refresh the permission status when the user comes back from Android settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                listenerAllowed = WhatsAppListener.isAllowed(context)
                notificationsAllowed = Notifier.canNotify(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsAllowed = Notifier.canNotify(context)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        ScreenTitle(t("Settings", "Igenamiterere"), onBack = onBack)

        SectionLabel(t("Protection", "Uburinzi"))
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t("Automatic WhatsApp protection", "Kurinda WhatsApp mu buryo bwikora"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(if (protectionOn) t("On", "Birakora") else t("Off", "Ntibikora"), color = Grey, fontSize = 14.sp)
                }
                Switch(
                    checked = protectionOn,
                    onCheckedChange = { protectionOn = it; Storage.setProtection(context, it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = CardColor, checkedTrackColor = Orange,
                        uncheckedThumbColor = Grey, uncheckedTrackColor = Cream, uncheckedBorderColor = Border
                    )
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                t(
                    "Genzura reads the text of new WhatsApp notifications, looks for links and warns you if one looks like a scam. This happens only on this phone.",
                    "Genzura isoma amatangazo mashya ya WhatsApp, igashakamo linki, ikakuburira iyo imwe isa n'iy'abatekamutwe. Ibi bikorerwa kuri iyi telefone gusa."
                ),
                color = Grey, fontSize = 14.sp, lineHeight = 20.sp
            )
        }

        SectionLabel(t("Language", "Ururimi"))
        SettingItem(t("English", "Kinyarwanda"), t("Tap to change to Kinyarwanda", "Kanda uhindure mu Cyongereza")) { Lang.switch(context) }

        SectionLabel(t("Permissions", "Impushya"))
        SettingItem(t("Notification access", "Gusoma amatangazo"), if (listenerAllowed) t("Allowed", "Byemewe") else t("Not allowed - tap to allow", "Ntibyemewe - kanda wemere")) {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        SettingItem(t("Show warnings", "Kwerekana imiburo"), if (notificationsAllowed) t("Allowed", "Byemewe") else t("Not allowed - tap to allow", "Ntibyemewe - kanda wemere")) {
            if (Build.VERSION.SDK_INT >= 33) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        SettingItem(t("Send test notification", "Ohereza umuburo w'igerageza"), t("Shows an example warning", "Werekana urugero rw'umuburo")) {
            sendTest(context)
        }

        SectionLabel(t("About", "Ibyerekeye Genzura"))
        Card {
            Text("Genzura 2.1", color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                t(
                    "Genzura checks links on this phone. Nothing is sent anywhere.\n\n" +
                        "It combines a verified list of Rwandan websites, checks for copied brand names, and a machine-learning model " +
                        "trained on more than 580,000 website names. It can make mistakes, so stay careful with any link that asks for money, a PIN or a password.",
                    "Genzura isuzumira linki kuri iyi telefone. Nta makuru yoherezwa ahandi.\n\n" +
                        "Ikoresha urutonde rw'imbuga nyakuri zo mu Rwanda, igenzura abiyitirira amazina y'ibigo bizwi, kandi ikoresha ubwenge bw'ubukorano " +
                        "bwigiye ku mazina y'imbuga arenga 580.000. Ishobora kwibeshya, bityo ujye witondera linki yose igusaba amafaranga, PIN cyangwa ijambobanga."
                ),
                color = Grey, fontSize = 14.sp, lineHeight = 20.sp
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun SettingItem(title: String, status: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .background(CardColor, RoundedCornerShape(20.dp))
            .border(BorderStroke(1.dp, Border), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(status, color = Grey, fontSize = 14.sp)
    }
}

private fun sendTest(context: Context) {
    val example = LinkChecker.check(context, "http://mtn-momo-bonus.weebly.com/claim", source = "Test") ?: return
    Notifier.warn(context, example)
}
