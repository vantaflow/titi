package com.titi.tv.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.titi.tv.ui.theme.TitiColors

/**
 * Saisie d'un texte (nom de chaîne, de groupe, code PIN…) dans un panneau à droite : le clavier de la box s'ouvre
 * sur le champ ; « OK » du clavier ou le bouton Valider rend le texte (`onDone`). Retour est géré par l'appelant.
 */
@Composable
fun TextInputPanel(
    title: String,
    initial: String,
    onDone: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    password: Boolean = false,
    /** Clavier de chiffres (code PIN). */
    numeric: Boolean = false,
) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { com.titi.tv.ui.common.requestFocusSoon(focus) }
    Column(modifier.fillMaxHeight().width(360.dp).background(TitiColors.Surface).padding(vertical = 28.dp, horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(title, color = TitiColors.Text, fontSize = 20.sp)
        hint?.let { Text(it, color = TitiColors.TextMuted, fontSize = 13.sp) }
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            textStyle = TextStyle(color = TitiColors.Text, fontSize = 18.sp),
            cursorBrush = SolidColor(TitiColors.Accent),
            visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = when {
                numeric && password -> androidx.compose.ui.text.input.KeyboardType.NumberPassword
                numeric -> androidx.compose.ui.text.input.KeyboardType.Number
                password -> androidx.compose.ui.text.input.KeyboardType.Password
                else -> androidx.compose.ui.text.input.KeyboardType.Text
            }),
            keyboardActions = KeyboardActions(onDone = { onDone(text) }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus)
                .background(TitiColors.SurfaceHigh, RoundedCornerShape(8.dp))
                .border(1.dp, TitiColors.Border, RoundedCornerShape(8.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        )
        Button(onClick = { onDone(text) }) { Text("Valider") }
    }
}
