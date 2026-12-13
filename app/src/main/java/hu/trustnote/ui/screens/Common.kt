package hu.trustnote.ui.screens

import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.doAfterTextChanged
import hu.trustnote.crypto.AuthType

/** PIN vagy jelszó mező. A jelszó-billentyűzet nem tanul és nem javasol szavakat. */
@Composable
fun SecretField(
    value: String,
    onValueChange: (String) -> Unit,
    type: AuthType,
    label: String,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Done,
    onDone: () -> Unit = {},
    isError: Boolean = false,
    enabled: Boolean = true,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = { v ->
            if (type == AuthType.PIN) onValueChange(v.filter { it.isDigit() }.take(16)) else onValueChange(v.take(128))
        },
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        isError = isError,
        modifier = modifier,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (type == AuthType.PIN) KeyboardType.NumberPassword else KeyboardType.Password,
            imeAction = imeAction,
            autoCorrectEnabled = false,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }, onGo = { onDone() }),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Elrejtés" else "Megjelenítés",
                    modifier = Modifier.size(20.dp),
                )
            }
        },
    )
}

fun validateSecret(type: AuthType, a: String, b: String): String? = when {
    type == AuthType.PIN && a.length < 4 -> "A PIN legalább 4 számjegy legyen (ajánlott: 6+)."
    type == AuthType.PASSWORD && a.length < 6 -> "A jelszó legalább 6 karakter legyen."
    a != b -> "A két érték nem egyezik."
    else -> null
}

/**
 * Natív szövegmező "inkognitó" billentyűzet-móddal (IME_FLAG_NO_PERSONALIZED_LEARNING):
 * a billentyűzet nem tanulja meg és nem menti el, amit a jegyzetbe írsz.
 */
@Composable
fun PrivateTextField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    textSizeSp: Float,
    bold: Boolean,
    singleLine: Boolean,
    modifier: Modifier = Modifier,
) {
    val textColor = MaterialTheme.colorScheme.onBackground.toArgb()
    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f).toArgb()
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val callback by rememberUpdatedState(onValueChange)
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            EditText(ctx).apply {
                background = null
                setPadding(0, 0, 0, 0)
                setTextColor(textColor)
                setHintTextColor(hintColor)
                highlightColor = Color(accent).copy(alpha = 0.35f).toArgb()
                this.hint = hint
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                gravity = Gravity.TOP or Gravity.START
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                    (if (singleLine) 0 else InputType.TYPE_TEXT_FLAG_MULTI_LINE)
                imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or
                    (if (singleLine) EditorInfo.IME_ACTION_NEXT else EditorInfo.IME_ACTION_NONE)
                if (singleLine) maxLines = 3
                isVerticalScrollBarEnabled = !singleLine
                setText(value)
                doAfterTextChanged { callback(it?.toString().orEmpty()) }
            }
        },
        update = { et -> if (et.text.toString() != value) et.setText(value) },
    )
}
