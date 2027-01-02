package com.alfrededison.aerolauncher.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.GlassCorners
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.glass.GlassSurface
import com.alfrededison.aerolauncher.glass.glassCoat
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.perf.PerformanceWidget
import com.alfrededison.aerolauncher.ui.AppIcon
import com.alfrededison.aerolauncher.ui.SheetHeader
import com.alfrededison.aerolauncher.ui.plate
import com.alfrededison.aerolauncher.ui.plateIf
import com.alfrededison.aerolauncher.ui.press
import com.alfrededison.aerolauncher.widgets.CellMetrics
import com.alfrededison.aerolauncher.widgets.WidgetChoice
import com.alfrededison.aerolauncher.widgets.WidgetOwner
import com.alfrededison.aerolauncher.widgets.isBuiltIn
import java.text.NumberFormat

/** Bảng thêm widget: cột trái là app có widget, bên phải là các widget của app đang chọn. */
@Composable
fun WidgetSheet(model: LauncherModel, metrics: CellMetrics, style: GlassStyle, modifier: Modifier = Modifier) {
    val owners by produceState<List<WidgetOwner>?>(null, metrics) { value = model.widgets.owners(metrics) }
    var chosen by remember { mutableStateOf<String?>(null) }
    val list = owners.orEmpty()
    val owner = list.find { it.id == chosen } ?: list.firstOrNull()
    Column(
        modifier.padding(
            start = Tokens.StartMenu.padding,
            end = Tokens.StartMenu.padding,
            bottom = Tokens.StartMenu.padding,
        ),
    ) {
        SheetHeader(stringResource(R.string.menu_add_widget), stringResource(R.string.close), model::closePanel)
        if (owners?.isEmpty() == true) {
            BasicText(
                stringResource(R.string.widgets_empty),
                Modifier.padding(Tokens.StartMenu.emptyPadding),
                style = AeroText.row,
            )
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Tokens.Sheet.gap)) {
            LazyColumn(
                Modifier.width(Tokens.WidgetSheet.ownersWidth).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(Tokens.WidgetSheet.ownerSpacing),
            ) {
                items(list, key = { it.id }) { item ->
                    Owner(item, chosen = item == owner) { chosen = item.id }
                }
            }
            if (owner != null) key(owner.id) { Shelf(model, owner, metrics, style, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Owner(owner: WidgetOwner, chosen: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(Tokens.WidgetSheet.ownerHeight)
            .plateIf(chosen, Tokens.Radius.largeButton, Tokens.Control.fillPressed)
            .semantics { selected = chosen }
            .press(role = Role.Tab, radius = Tokens.Radius.largeButton, onClick = onClick)
            .padding(horizontal = Tokens.ContextMenu.padding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Tokens.WidgetSheet.ownerGap, Alignment.CenterVertically),
    ) {
        AppIcon(owner.icon, Tokens.WidgetSheet.ownerIcon, Tokens.Radius.listIcon)
        BasicText(
            owner.label,
            style = (if (chosen) AeroText.bodyStrong else AeroText.body)
                .copy(fontSize = Tokens.Type.small, textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Shelf(
    model: LauncherModel,
    owner: WidgetOwner,
    metrics: CellMetrics,
    style: GlassStyle,
    modifier: Modifier,
) {
    if (owner.choices.any { it.provider.isBuiltIn }) {
        DisposableEffect(Unit) {
            model.previewingPerformance = true
            onDispose { model.previewingPerformance = false }
        }
    }
    LazyColumn(
        modifier
            .fillMaxHeight()
            .plate(Tokens.Control.paneFill, Tokens.Radius.listPane, Tokens.Control.paneBorder)
            .clip(RoundedCornerShape(Tokens.Radius.listPane)),
        contentPadding = PaddingValues(Tokens.WidgetSheet.panePadding),
        verticalArrangement = Arrangement.spacedBy(Tokens.WidgetSheet.shelfSpacing),
    ) {
        items(owner.choices, key = { "${it.provider}/${it.label}/${it.width}x${it.height}" }) { choice ->
            Column(verticalArrangement = Arrangement.spacedBy(Tokens.WidgetSheet.previewGap)) {
                Preview(model, choice, metrics, style, Modifier.align(Alignment.CenterHorizontally))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText(choice.label, style = AeroText.rowStrong)
                        BasicText(sizeText(choice), style = AeroText.small)
                    }
                    Box(
                        Modifier
                            .height(Tokens.Control.touch)
                            .plate(Tokens.Control.solid, Tokens.Radius.largeButton)
                            .press(radius = Tokens.Radius.largeButton) { model.requestWidget(choice) }
                            .padding(horizontal = Tokens.WidgetSheet.addPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            stringResource(R.string.add),
                            style = AeroText.bodyStrong.copy(color = Tokens.Palette.textOnLight),
                        )
                    }
                }
            }
        }
    }
}

/** Cỡ tính theo ô icon, nên nửa hàng hiện thành ",5", hoặc ".5" tùy ngôn ngữ. */
@Composable
private fun sizeText(choice: WidgetChoice): String {
    val number = NumberFormat.getInstance(LocalConfiguration.current.locales[0])
    return stringResource(R.string.widget_size, choice.width, number.format(choice.height / Tokens.Grid.ICON_HALF_ROWS.toDouble()))
}

/** Bản xem trước dựng đúng cỡ thật rồi thu nhỏ cho vừa bảng. */
@Composable
private fun Preview(
    model: LauncherModel,
    choice: WidgetChoice,
    metrics: CellMetrics,
    style: GlassStyle,
    modifier: Modifier,
) {
    val real = DpSize(
        metrics.cell.width * choice.width - metrics.inset * 2,
        metrics.cell.height * choice.height - metrics.inset * 2,
    )
    val add = stringResource(R.string.widget_add, choice.label)
    BoxWithConstraints(modifier) {
        // Máy hẹp thì khung bên phải không đủ previewMaxWidth
        val width = minOf(Tokens.WidgetSheet.previewMaxWidth, maxWidth)
        val scale = minOf(1f, width / real.width, Tokens.WidgetSheet.previewMaxHeight / real.height)
        Box(
            Modifier
                .size(real.width * scale, real.height * scale)
                .semantics { contentDescription = add },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .requiredSize(real)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .glassCoat(style, GlassSurface.Widget, GlassCorners(Tokens.Radius.widget))
                    .clip(RoundedCornerShape(Tokens.Radius.widget)),
            ) {
                if (choice.provider.isBuiltIn) {
                    PerformanceWidget(model, Cell(0, 0, choice.width, choice.height), real, Modifier.requiredSize(real), hidden = true)
                } else {
                    model.widgets.Preview(choice, real, Modifier.requiredSize(real))
                }
            }
            // Phủ lên trên để chạm vào bản xem trước cũng là thêm
            Box(Modifier.matchParentSize().press(radius = Tokens.Radius.widget) { model.requestWidget(choice) })
        }
    }
}
