package com.example.clashapp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private class Lib(
    val name: String,
    val version: String,
    val license: String,
    val author: String,
    val use: String,
    val url: String
)

private const val APACHE = "Apache License 2.0"

private val LIBS = listOf(
    Lib("Kotlin", "2.0.21", APACHE, "JetBrains", "Programming language and standard library", "https://kotlinlang.org"),
    Lib(
        "Jetpack Compose (UI, Foundation, Material 3)", "BOM 2024.12.01", APACHE, "Google / AndroidX",
        "The whole user interface", "https://developer.android.com/jetpack/compose"
    ),
    Lib(
        "AndroidX Activity Compose", "1.9.3", APACHE, "Google / AndroidX",
        "Hosts the Compose screens and handles the back button",
        "https://developer.android.com/jetpack/androidx/releases/activity"
    ),
    Lib(
        "AndroidX Lifecycle (ViewModel, runtime-compose)", "2.8.7", APACHE, "Google / AndroidX",
        "Keeps screen data across rotation and pauses updates while the app is hidden",
        "https://developer.android.com/jetpack/androidx/releases/lifecycle"
    ),
    Lib(
        "AndroidX Core KTX", "1.13.1", APACHE, "Google / AndroidX",
        "Android platform helpers (status bar colors, sharing the downloaded update with the installer)",
        "https://developer.android.com/jetpack/androidx/releases/core"
    ),
    Lib(
        "AndroidX WorkManager", "2.9.1", APACHE, "Google / AndroidX",
        "Runs the background snapshot saving", "https://developer.android.com/jetpack/androidx/releases/work"
    ),
    Lib("Retrofit", "2.11.0", APACHE, "Square", "Requests data from the Clash Royale API", "https://square.github.io/retrofit/"),
    Lib(
        "Retrofit Gson converter", "2.11.0", APACHE, "Square",
        "Turns API answers into app data", "https://github.com/square/retrofit/tree/trunk/retrofit-converters/gson"
    ),
    Lib("OkHttp", "4.12.0", APACHE, "Square", "Network connection for the API and for update downloads", "https://square.github.io/okhttp/"),
    Lib("Gson", "via Retrofit converter", APACHE, "Google", "Reads JSON and stores saved history", "https://github.com/google/gson"),
    Lib("Coil", "2.7.0", APACHE, "Coil Contributors", "Loads the card images", "https://coil-kt.github.io/coil/"),
    Lib(
        "Lucide icons", "icon outlines", "ISC License (parts MIT)", "Lucide Contributors, Cole Bemis (Feather)",
        "All interface icons (the outlines are drawn from their path data)", "https://lucide.dev"
    ),
    Lib(
        "Android Gradle Plugin and Gradle", "8.7.3 / 8.11.1", APACHE, "Google / Gradle Inc.",
        "Build tools only, not part of the running app", "https://developer.android.com/build"
    )
)

private const val APACHE_NOTICE =
    "Licensed under the Apache License, Version 2.0 (the \"License\"); you may not use these libraries except in " +
        "compliance with the License. You may obtain a copy of the License at " +
        "http://www.apache.org/licenses/LICENSE-2.0\n\n" +
        "Unless required by applicable law or agreed to in writing, software distributed under the License is " +
        "distributed on an \"AS IS\" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or " +
        "implied. See the License for the specific language governing permissions and limitations under the License."

private const val ISC_TEXT =
    "ISC License\n\n" +
        "Copyright (c) for portions of Lucide are held by Cole Bemis 2013-2022 as part of Feather (MIT). " +
        "All other copyright (c) for Lucide are held by Lucide Contributors 2022.\n\n" +
        "Permission to use, copy, modify, and/or distribute this software for any purpose with or without fee is " +
        "hereby granted, provided that the above copyright notice and this permission notice appear in all copies.\n\n" +
        "THE SOFTWARE IS PROVIDED \"AS IS\" AND THE AUTHOR DISCLAIMS ALL WARRANTIES WITH REGARD TO THIS SOFTWARE " +
        "INCLUDING ALL IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE " +
        "FOR ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES WHATSOEVER RESULTING FROM LOSS " +
        "OF USE, DATA OR PROFITS, WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING " +
        "OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE."

private const val MIT_TEXT =
    "MIT License (applies to the portions of the icons derived from Feather)\n\n" +
        "Copyright (c) 2013-2022 Cole Bemis\n\n" +
        "Permission is hereby granted, free of charge, to any person obtaining a copy of this software and " +
        "associated documentation files (the \"Software\"), to deal in the Software without restriction, including " +
        "without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell " +
        "copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the " +
        "following conditions:\n\n" +
        "The above copyright notice and this permission notice shall be included in all copies or substantial " +
        "portions of the Software.\n\n" +
        "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT " +
        "LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO " +
        "EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER " +
        "IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR " +
        "THE USE OR OTHER DEALINGS IN THE SOFTWARE."

private const val FAN_CONTENT =
    "This content is not affiliated with, endorsed, sponsored, or specifically approved by Supercell and " +
        "Supercell is not responsible for it. For more information see Supercell's Fan Content Policy: " +
        "www.supercell.com/fan-content-policy"

@Composable
fun LibrariesPage(vm: MainViewModel) {
    val uri = LocalUriHandler.current
    val primary = MaterialTheme.colorScheme.primary

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.clip(CircleShape).clickable { vm.settingsSub = 0 }.padding(8.dp),
                contentAlignment = Alignment.Center
            ) { AppIcon(Ico.ArrowLeft, iconSize = 24.dp) }
            Spacer(Modifier.width(8.dp))
            Text("Libraries & credits", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }

        Panel {
            PanelTitle("Data and trademarks")
            Muted(
                "Game data comes from the official Clash Royale API provided by Supercell, reached through the " +
                    "community proxy run by RoyaleAPI. Card images are served by the API. " +
                    "Clash Royale and Supercell are trademarks of Supercell.",
                12
            )
            Muted(FAN_CONTENT, 11)
            LinkText("https://developer.clashroyale.com", uri)
            LinkText("https://royaleapi.com", uri)
        }

        Text("Libraries", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        LIBS.forEach { lib ->
            Panel {
                Text(lib.name, fontWeight = FontWeight.Bold)
                Muted("${lib.version}  \u2022  ${lib.license}", 11)
                Muted("by ${lib.author}", 11)
                Muted(lib.use, 12)
                LinkText(lib.url, uri)
            }
        }

        LicenseBox("Apache License 2.0 notice", APACHE_NOTICE, "https://www.apache.org/licenses/LICENSE-2.0", uri)
        LicenseBox("Lucide icons: ISC License", ISC_TEXT, "https://lucide.dev/license", uri)
        LicenseBox("Feather icons: MIT License", MIT_TEXT, "https://github.com/feathericons/feather", uri)

        Panel {
            Muted("StatsApp is made with Claude Code by cardboard.", 12)
            Text(
                "Thank you to everyone who builds and shares the tools above.",
                fontSize = 12.sp, color = primary
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun LinkText(url: String, uri: androidx.compose.ui.platform.UriHandler) {
    Text(
        url,
        Modifier.clickable { try { uri.openUri(url) } catch (e: Exception) { } },
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun LicenseBox(title: String, text: String, url: String, uri: androidx.compose.ui.platform.UriHandler) {
    var open by remember { mutableStateOf(false) }
    Panel {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PanelTitle(title)
            AppIcon(if (open) Ico.ChevronUp else Ico.ChevronDown, iconSize = 22.dp)
        }
        if (open) {
            Muted(text, 11)
            LinkText(url, uri)
        }
    }
}
