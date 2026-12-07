package app.svitlograf.ui.main

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeUIViewController
import app.svitlograf.ui.component.LocalWidgetPreview
import app.svitlograf.ui.island.LocalNativeComponents
import app.svitlograf.ui.island.NativeComponents
import app.svitlograf.ui.island.WidgetPreviewIsland
import app.svitlograf.ui.theme.SvitlografTheme
import platform.UIKit.UIViewController

/** The settings screen for the Swift app; [components] is its SwiftUI factory. */
fun mainViewController(
    components: NativeComponents,
    shell: AppShell,
    inbox: AppInbox,
): UIViewController {
    AppLocale.restore()

    return ComposeUIViewController {
        AppLocaleContent {
            SvitlografTheme {
                CompositionLocalProvider(
                    LocalNativeComponents provides components,
                    LocalAppShell provides shell,
                    LocalWidgetPreview provides { preview, modifier ->
                        WidgetPreviewIsland(preview, modifier)
                    },
                ) {
                    MainScreen(remember { IosMainHost(shell, inbox) })
                }
            }
        }
    }
}
