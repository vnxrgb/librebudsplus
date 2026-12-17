/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
    Modified for LibreBuds (2026): adapted to FreeBuds; see NOTICE.
*/

package io.github.librebuds.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.tooling.preview.Devices.PIXEL_9_PRO_XL
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.librebuds.R

val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs
)

// Inter (SIL Open Font License), downloaded through Google Fonts; replaces the proprietary SF Pro used upstream.
val interFamily = FontFamily(
    androidx.compose.ui.text.googlefonts.Font(googleFont = GoogleFont("Inter"), fontProvider = provider, weight = FontWeight.Normal),
    androidx.compose.ui.text.googlefonts.Font(googleFont = GoogleFont("Inter"), fontProvider = provider, weight = FontWeight.Medium),
    androidx.compose.ui.text.googlefonts.Font(googleFont = GoogleFont("Inter"), fontProvider = provider, weight = FontWeight.SemiBold),
    androidx.compose.ui.text.googlefonts.Font(googleFont = GoogleFont("Inter"), fontProvider = provider, weight = FontWeight.Bold),
)

val AppleTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = interFamily),
        displayMedium = displayMedium.copy(fontFamily = interFamily),
        displaySmall = displaySmall.copy(fontFamily = interFamily),

        headlineLarge = headlineLarge.copy(fontFamily = interFamily),
        headlineMedium = headlineMedium.copy(fontFamily = interFamily),
        headlineSmall = headlineSmall.copy(fontFamily = interFamily),

        titleLarge = titleLarge.copy(fontFamily = interFamily),
        titleMedium = titleMedium.copy(fontFamily = interFamily),
        titleSmall = titleSmall.copy(fontFamily = interFamily),

        bodyLarge = bodyLarge.copy(fontFamily = interFamily),
        bodyMedium = bodyMedium.copy(
            fontFamily = interFamily,
            fontSize = 16.sp
        ),
        bodySmall = bodySmall.copy(
            fontFamily = interFamily,
            fontSize = 14.sp,
            lineHeight = 18.sp
        ),

        labelLarge = labelLarge.copy(fontFamily = interFamily),

        labelMedium = labelMedium.copy(
            fontFamily = interFamily,
            fontSize = 16.sp,
        ),
        labelMediumEmphasized = labelMediumEmphasized.copy(
            fontFamily = interFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        ),
        labelSmallEmphasized = labelSmallEmphasized.copy(
            fontFamily = interFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    )
}

private fun robotoFlex(
    wght: Float = 400f,
    slnt: Float = 0f,
    grad: Float = 0f,
    wdth: Float = 100f,
    xtra: Float = 468f,
    xopq: Float = 96f,
    yopq: Float = 79f,
) = FontFamily(
    androidx.compose.ui.text.googlefonts.Font(
        googleFont = GoogleFont("Roboto Flex"),
        fontProvider = provider,
        variationSettings = FontVariation.Settings(
            FontVariation.Setting("wght", wght),
            FontVariation.Setting("wdth", wdth),
            FontVariation.Setting("slnt", slnt),
            FontVariation.Setting("grad", grad),
            FontVariation.Setting("xtra", xtra),
            FontVariation.Setting("xopq", xopq),
            FontVariation.Setting("yopq", yopq),
        )
    )
)

val display = robotoFlex(
    wght = 600f,
    grad = 0f,
    wdth = 100f
)

val displayEmphasized = robotoFlex(
    wght = 650f,
    slnt = 0f,
    grad = 0f,
    wdth = 100f,
)

val body = robotoFlex()

val bodyEmphasized = robotoFlex(
    wght = 500f,
    wdth = 100f,
    grad = 0f,
)

val label = robotoFlex(
    wght = 400f,
    grad = 0f
)

val labelEmphasized = robotoFlex(
    wght = 500f,
    wdth = 100f,
    grad = 0f
)


// Compact typography: the previous 24–32sp title overrides overwhelmed real phones.
// Keep a readable hierarchy and reserve display sizes for genuine hero content.
val MaterialTypography = Typography().run {
    copy(
        titleSmall = titleSmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 21.sp),
        titleMedium = titleMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 24.sp),
        titleLarge = titleLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, lineHeight = 30.sp),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        bodySmall = bodySmall.copy(fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
        bodyMedium = bodyMedium.copy(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
        bodyLarge = bodyLarge.copy(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp),
        labelSmall = labelSmall.copy(fontWeight = FontWeight.Normal, fontSize = 12.sp),
        labelMedium = labelMedium.copy(fontWeight = FontWeight.Medium, fontSize = 13.sp),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp),
        labelMediumEmphasized = labelMediumEmphasized.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmallEmphasized = bodySmallEmphasized.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 13.sp)
    )
}

@Preview(
    name = "Typography Showcase",
    showBackground = true,
    device = PIXEL_9_PRO_XL
)
@Composable
private fun TypographyPreview() {
    LibreBudsTheme() {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(28.dp))
                .padding(24.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Display Large",
                    style = MaterialTheme.typography.displayLarge
                )

                Text(
                    "Display Large Emphasized",
                    style = MaterialTheme.typography.displayLargeEmphasized
                )

                Text(
                    "Display Medium",
                    style = MaterialTheme.typography.displayMedium
                )

                Text(
                    "Display Medium Emphasized",
                    style = MaterialTheme.typography.displayMediumEmphasized
                )

                Text(
                    "Display Small",
                    style = MaterialTheme.typography.displaySmall
                )

                Text(
                    "Display Small Emphasized",
                    style = MaterialTheme.typography.displaySmallEmphasized
                )

                HorizontalDivider()

                Text(
                    "Body Large",
                    style = MaterialTheme.typography.bodyLarge
                )

                Text(
                    "Body Large Emphasized",
                    style = MaterialTheme.typography.bodyLargeEmphasized
                )

                Text(
                    "Body Medium",
                    style = MaterialTheme.typography.bodyMedium
                )

                Text(
                    "Body Medium Emphasized",
                    style = MaterialTheme.typography.bodyMediumEmphasized
                )

                Text(
                    "Body Small",
                    style = MaterialTheme.typography.bodySmall
                )

                Text(
                    "Body Small Emphasized",
                    style = MaterialTheme.typography.bodySmallEmphasized
                )

                HorizontalDivider()

                Text(
                    "Label Large",
                    style = MaterialTheme.typography.labelLarge
                )

                Text(
                    "Label Large Emphasized",
                    style = MaterialTheme.typography.labelLargeEmphasized
                )

                Text(
                    "Label Medium",
                    style = MaterialTheme.typography.labelMedium
                )

                Text(
                    "Label Medium Emphasized",
                    style = MaterialTheme.typography.labelMediumEmphasized
                )

                Text(
                    "Label Small",
                    style = MaterialTheme.typography.labelSmall
                )

                Text(
                    "Label Small Emphasized",
                    style = MaterialTheme.typography.labelSmallEmphasized
                )
            }
        }
    }
}
