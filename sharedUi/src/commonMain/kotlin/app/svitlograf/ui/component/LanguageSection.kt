package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.localization.AppLanguage
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.section_language
import app.svitlograf.ui.label
import app.svitlograf.ui.preview.PreviewFakes
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

/** Picks the app language out of [languages], with [selected] checked. */
@Composable
fun LanguageSection(
    languages: List<AppLanguage>,
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
) {
    Text(
        stringResource(Res.string.section_language),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, top = 24.dp, bottom = 10.dp),
    )

    SegCard {
        ConnectedToggleRow(
            labels = languages.map { stringResource(it.label) },
            selected = languages.indexOf(selected),
        ) { onSelect(languages[it]) }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun LanguageSectionSystemPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            LanguageSection(PreviewFakes.languages, AppLanguage.SYSTEM) {}
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun LanguageSectionUkrainianPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            LanguageSection(PreviewFakes.languages, AppLanguage.UKRAINIAN) {}
        }
    }
}
