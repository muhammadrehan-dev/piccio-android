package com.piccio.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.piccio.app.ui.theme.PiccioColors

/**
 * Reusable 6-box OTP digit input (`[ 4 ][ 8 ][ 2 ] - [ 9 ][ 1 ][ 6 ]`) in Piccio's
 * OLED Black & Electric Blue aesthetic. Supports typing, backspace, and pasting 6 digits.
 */
@Composable
fun OtpDigitBoxes(
    code: String,
    onCodeChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    autoFocus: Boolean = false,
    onComplete: ((String) -> Unit)? = null,
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    BasicTextField(
        value = code,
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }.take(6)
            onCodeChange(digits)
            if (digits.length == 6 && code.length < 6) {
                onComplete?.invoke(digits)
            }
        },
        singleLine = true,
        cursorBrush = SolidColor(Color.Transparent),
        textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(
            onDone = { if (code.length == 6) onComplete?.invoke(code) },
        ),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        decorationBox = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { runCatching { focusRequester.requestFocus() } },
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (index in 0 until 6) {
                    if (index == 3) {
                        Box(
                            modifier = Modifier
                                .width(8.dp)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.28f)),
                        )
                    }
                    val char = code.getOrNull(index)
                    val isCurrent = index == code.length.coerceAtMost(5) && code.length < 6
                    val isFilled = char != null
                    val borderColor = when {
                        isError -> PiccioColors.Danger
                        isCurrent -> PiccioColors.IosBlue
                        isFilled -> Color(0xFF7CEEFF).copy(alpha = 0.7f)
                        else -> Color.White.copy(alpha = 0.14f)
                    }
                    val bgColor = when {
                        isError -> PiccioColors.Danger.copy(alpha = 0.10f)
                        isCurrent -> PiccioColors.IosBlue.copy(alpha = 0.16f)
                        isFilled -> Color(0xFF1A2230)
                        else -> Color(0xFF141820)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(bgColor)
                            .border(
                                width = if (isCurrent || isError) 1.5.dp else 0.9.dp,
                                color = borderColor,
                                shape = RoundedCornerShape(14.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (char != null) {
                            Text(
                                text = char.toString(),
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                        } else if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(22.dp)
                                    .clip(CircleShape)
                                    .background(PiccioColors.IosBlue),
                            )
                        }
                    }
                }
            }
        },
    )
}

/**
 * Premium OLED Liquid Glass 2FA Login Verification Dialog with 6 individual OTP digit boxes
 * and 1-tap clipboard paste.
 */
@Composable
fun TwoFactorChallengeDialog(
    code: String,
    isLoading: Boolean,
    error: String?,
    onCodeChange: (String) -> Unit,
    onVerify: (String) -> Unit,
    onVerifyRecoveryCode: ((String) -> Unit)? = null,
    onCancel: () -> Unit,
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var useRecovery by remember { mutableStateOf(false) }
    var recoveryInput by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = { if (!isLoading) onCancel() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = !isLoading,
            dismissOnBackPress = !isLoading,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF141A24), Color(0xFF0E1117)),
                    ),
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(PiccioColors.IosBlue.copy(alpha = 0.5f), Color.White.copy(alpha = 0.10f)),
                    ),
                    shape = RoundedCornerShape(26.dp),
                )
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(PiccioColors.IosBlue.copy(alpha = 0.16f))
                    .border(1.dp, PiccioColors.IosBlue.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = PiccioColors.IosBlue,
                    modifier = Modifier.size(30.dp),
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "Two-Factor Verification",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (useRecovery) {
                    "Enter one of your single-use 2FA recovery codes to finish signing in."
                } else {
                    "Enter the 6-digit code from your authenticator app to finish signing in."
                },
                color = PiccioColors.DarkTextSecondary,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(22.dp))

            if (useRecovery) {
                BasicTextField(
                    value = recoveryInput,
                    onValueChange = { recoveryInput = it.trim().uppercase().take(32) },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    ),
                    cursorBrush = SolidColor(PiccioColors.IosBlue),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (recoveryInput.isNotBlank() && !isLoading) {
                                onVerifyRecoveryCode?.invoke(recoveryInput)
                            }
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF141820))
                        .border(1.2.dp, PiccioColors.IosBlue, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.Center) {
                            if (recoveryInput.isEmpty()) {
                                Text(
                                    text = "XXXX-XXXX",
                                    color = PiccioColors.DarkTextSecondary.copy(alpha = 0.6f),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 16.sp,
                                )
                            }
                            inner()
                        }
                    },
                )
            } else {
                OtpDigitBoxes(
                    code = code,
                    onCodeChange = onCodeChange,
                    isError = !error.isNullOrBlank(),
                    autoFocus = true,
                    onComplete = { completed ->
                        if (!isLoading) onVerify(completed)
                    },
                )
            }

            Spacer(Modifier.height(12.dp))

            // 1-tap Paste Code pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .clickable(enabled = !isLoading) {
                        val raw = clipboard.getText()?.text.orEmpty().trim()
                        if (useRecovery) {
                            if (raw.isNotEmpty()) recoveryInput = raw.uppercase().take(32)
                        } else {
                            val pasted = raw.filter { it.isDigit() }.take(6)
                            if (pasted.isNotEmpty()) {
                                onCodeChange(pasted)
                                if (pasted.length == 6) onVerify(pasted)
                            }
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = null,
                    tint = Color(0xFF7CEEFF),
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (useRecovery) "Paste Recovery Code" else "Paste Code",
                    color = Color(0xFF7CEEFF),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            if (onVerifyRecoveryCode != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (useRecovery) "Use 6-digit authenticator code instead" else "Use a recovery code instead",
                    color = PiccioColors.IosBlue,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isLoading) { useRecovery = !useRecovery }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            if (!error.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = error,
                    color = PiccioColors.Danger,
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(20.dp))

            val canVerify = if (useRecovery) {
                recoveryInput.isNotBlank() && !isLoading
            } else {
                code.length == 6 && !isLoading
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (canVerify) PiccioColors.IosBlue else Color(0xFF1E2634))
                    .clickable(enabled = canVerify) {
                        if (useRecovery) onVerifyRecoveryCode?.invoke(recoveryInput)
                        else onVerify(code)
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Text(
                        text = "Verify & Sign In",
                        color = if (canVerify) Color.White else PiccioColors.DarkTextSecondary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !isLoading, onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Cancel",
                    color = PiccioColors.DarkTextSecondary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}
