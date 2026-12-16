package com.inktrail.reader.ui.reader.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inktrail.reader.domain.model.HighlightRange
import com.inktrail.reader.ui.components.InkAlertDialog
import com.inktrail.reader.ui.reader.TextSelectionState
import com.inktrail.reader.ui.theme.HighlightAmber
import com.inktrail.reader.ui.theme.HighlightRose
import com.inktrail.reader.ui.theme.HighlightSage
import com.inktrail.reader.ui.theme.HighlightSky
import com.inktrail.reader.ui.theme.LxgwWenKaiFontFamily
import com.inktrail.reader.ui.theme.ReaderPalette

val HighlightColorChoices = listOf(
    HighlightAmber to "暖黄",
    HighlightSage to "浅绿",
    HighlightSky to "晴蓝",
    HighlightRose to "绯粉"
)

@Composable
fun AddNoteForSelectionDialog(
    selection: TextSelectionState,
    palette: ReaderPalette,
    onSaveHighlightWithNote: (colorHex: Long, noteContent: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedColor by remember { mutableLongStateOf(HighlightAmber) }
    var noteText by remember { mutableStateOf("") }

    InkAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.primaryText,
        textContentColor = palette.primaryText,
        borderColor = palette.divider,
        title = {
            Text(
                text = "写想法与批注",
                fontFamily = LxgwWenKaiFontFamily,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    color = palette.background,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(10.dp)) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(42.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(selectedColor))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = selection.selectedText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.secondaryText,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "色标",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.secondaryText,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    HighlightColorChoices.forEach { (hex, label) ->
                        val isSelected = selectedColor == hex
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .selectable(
                                    selected = isSelected,
                                    role = Role.RadioButton,
                                    onClick = { selectedColor = hex }
                                )
                                .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) palette.accent else palette.divider,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = Color(0xFF1D2126),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("批注内容") },
                    placeholder = { Text("记录感想、伏笔或人物线索…") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.primaryText,
                        unfocusedTextColor = palette.primaryText,
                        cursorColor = palette.accent,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.divider,
                        focusedLabelColor = palette.accent,
                        unfocusedLabelColor = palette.secondaryText,
                        focusedPlaceholderColor = palette.secondaryText.copy(alpha = 0.7f),
                        unfocusedPlaceholderColor = palette.secondaryText.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveHighlightWithNote(
                        selectedColor,
                        noteText.trim().takeIf { it.isNotEmpty() }
                    )
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                    disabledContainerColor = palette.disabledContainer,
                    disabledContentColor = palette.disabledContent
                )
            ) {
                Text("保存批注")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = palette.secondaryText)
            ) {
                Text("取消", color = palette.secondaryText)
            }
        }
    )
}

@Composable
fun EditAnnotationDialog(
    annotation: HighlightRange,
    palette: ReaderPalette,
    onSaveNote: (noteContent: String?) -> Unit,
    onDeleteAnnotation: () -> Unit,
    onDismiss: () -> Unit
) {
    var noteText by remember(annotation.id) {
        mutableStateOf(annotation.noteContent.orEmpty())
    }

    InkAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.primaryText,
        textContentColor = palette.primaryText,
        borderColor = palette.divider,
        title = {
            Text(
                text = if (annotation.isBookmark) "编辑书签备注" else "查看 / 编辑批注",
                fontFamily = LxgwWenKaiFontFamily,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    color = palette.background,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(10.dp)) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(40.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (annotation.isBookmark) palette.sealAccent else Color(annotation.colorHex))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = annotation.selectedText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.secondaryText,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("批注内容") },
                    placeholder = { Text("输入或清空笔记…") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.primaryText,
                        unfocusedTextColor = palette.primaryText,
                        cursorColor = palette.accent,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.divider,
                        focusedLabelColor = palette.accent,
                        unfocusedLabelColor = palette.secondaryText,
                        focusedPlaceholderColor = palette.secondaryText.copy(alpha = 0.7f),
                        unfocusedPlaceholderColor = palette.secondaryText.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                TextButton(
                    onClick = onDeleteAnnotation,
                    colors = ButtonDefaults.textButtonColors(contentColor = palette.error),
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = palette.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("删除该条标注", color = palette.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveNote(noteText.trim().takeIf { it.isNotEmpty() }) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                    disabledContainerColor = palette.disabledContainer,
                    disabledContentColor = palette.disabledContent
                )
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = palette.secondaryText)
            ) {
                Text("关闭", color = palette.secondaryText)
            }
        }
    )
}
