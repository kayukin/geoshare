package page.ooooo.geoshare.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.datastore.preferences.core.MutablePreferences
import page.ooooo.geoshare.R
import page.ooooo.geoshare.data.di.defaultFakeUserPreferences
import page.ooooo.geoshare.data.preferences.CachingPreference
import page.ooooo.geoshare.data.preferences.CachingTtlPreference
import page.ooooo.geoshare.data.preferences.UserPreferenceValues
import page.ooooo.geoshare.ui.theme.AppTheme
import page.ooooo.geoshare.ui.theme.LocalSpacing
import kotlin.time.DurationUnit
import kotlin.time.Duration.Companion.minutes

@Composable
fun UserPreferenceCachingListItem(
    index: Int,
    count: Int,
    selected: Boolean,
    values: UserPreferenceValues,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    SegmentedListItem(
        selected = selected,
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = modifier,
        supportingContent = {
            CachingPreferenceValue(values)
        },
        colors = segmentedListColors(),
    ) {
        Text(
            stringResource(R.string.user_preferences_caching_title),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
fun UserPreferenceCachingControls(
    billingAppNameResId: Int,
    onBack: () -> Unit,
    onClearCache: () -> Unit,
    onNavigateToBillingScreen: () -> Unit,
    onValueChange: (transform: (preferences: MutablePreferences) -> Unit) -> Unit,
    values: UserPreferenceValues,
    wide: Boolean,
) {
    val spacing = LocalSpacing.current
    val enabled = CachingPreference.getValue(values)

    UserPreferenceControls(
        titleResId = R.string.user_preferences_caching_title,
        billingAppNameResId = billingAppNameResId,
        wide = wide,
        description = {
            stringResource(R.string.user_preferences_caching_description)
        },
        onBack = onBack,
        onNavigateToBillingScreen = onNavigateToBillingScreen,
    ) {
        item(key = "caching_enabled_control", contentType = "checkbox") {
            CheckboxWithLabel(
                label = stringResource(R.string.user_preferences_caching_enable),
                checked = enabled,
                onCheckedChange = { checked ->
                    onValueChange { preferences ->
                        CachingPreference.setValue(preferences, checked)
                    }
                },
                modifier = Modifier
                    .testTag("geoShareUserPreferenceCachingEnabled")
                    .padding(horizontal = spacing.windowPadding)
                    .padding(top = spacing.tiny),
            )
        }
        item(key = "caching_ttl_label", contentType = "paragraph_text") {
            ParagraphText(
                stringResource(R.string.user_preferences_caching_ttl_title),
                Modifier
                    .padding(horizontal = spacing.windowPadding)
                    .padding(top = spacing.small, bottom = spacing.tiny),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        userPreferenceTextControl(
            key = "caching_ttl_control",
            userPreference = CachingTtlPreference,
            values = values,
            onValueChange = onValueChange,
            enabled = enabled,
            error = {
                stringResource(
                    R.string.user_preferences_number_error_range,
                    CachingTtlPreference.minMinutes,
                    CachingTtlPreference.maxMinutes,
                )
            },
            suffix = {
                stringResource(R.string.minutes_unit)
            },
            modifier = Modifier.testTag("geoShareUserPreferenceCachingTtl"),
        )
        item(key = "caching_clear_cache_button", contentType = "button") {
            Button(
                onClick = onClearCache,
                modifier = Modifier
                    .testTag("geoShareUserPreferenceClearCache")
                    .padding(horizontal = spacing.windowPadding)
                    .padding(top = spacing.small)
                    .fillMaxWidth(),
            ) {
                Text(stringResource(R.string.user_preferences_caching_clear))
            }
        }
    }
}

@Composable
private fun CachingPreferenceValue(values: UserPreferenceValues) {
    val enabled = CachingPreference.getValue(values)
    Text(
        if (enabled) {
            val minutes = CachingTtlPreference.getValue(values).toInt(DurationUnit.MINUTES)
            pluralStringResource(R.plurals.minutes, minutes, minutes)
        } else {
            stringResource(R.string.user_preferences_caching_disabled)
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun ListItemPreview() {
    AppTheme {
        Surface {
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                UserPreferenceCachingListItem(
                    index = 0,
                    count = 1,
                    selected = false,
                    values = defaultFakeUserPreferences,
                    onClick = {},
                )
            }
        }
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DarkListItemPreview() {
    AppTheme {
        Surface {
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                UserPreferenceCachingListItem(
                    index = 0,
                    count = 1,
                    selected = false,
                    values = defaultFakeUserPreferences,
                    onClick = {},
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ControlsPreview() {
    AppTheme {
        Surface {
            UserPreferenceCachingControls(
                billingAppNameResId = R.string.app_name_pro,
                onBack = {},
                onClearCache = {},
                onNavigateToBillingScreen = {},
                onValueChange = {},
                values = defaultFakeUserPreferences.copy(caching = true, cachingTtl = 30.minutes),
                wide = true,
            )
        }
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DarkControlsPreview() {
    AppTheme {
        Surface {
            UserPreferenceCachingControls(
                billingAppNameResId = R.string.app_name_pro,
                onBack = {},
                onClearCache = {},
                onNavigateToBillingScreen = {},
                onValueChange = {},
                values = defaultFakeUserPreferences.copy(caching = true, cachingTtl = 30.minutes),
                wide = true,
            )
        }
    }
}

@Preview(showBackground = true, device = Devices.TABLET)
@Composable
private fun TabletControlsPreview() {
    AppTheme {
        Surface {
            UserPreferenceCachingControls(
                billingAppNameResId = R.string.app_name_pro,
                onBack = {},
                onClearCache = {},
                onNavigateToBillingScreen = {},
                onValueChange = {},
                values = defaultFakeUserPreferences,
                wide = false,
            )
        }
    }
}
