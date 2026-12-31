package com.logicfolio.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.logicfolio.app.R
import com.logicfolio.app.theme.FolioShapes
import com.logicfolio.app.theme.LocalReducedMotion
import com.logicfolio.app.tutorial.TutorialPhase
import com.logicfolio.showcase.TextKey
import com.logicfolio.showcase.TutorialStep

@Composable
internal fun SocraticDialogueCard(
    phase: TutorialPhase,
    step: TutorialStep,
    nudgeKey: TextKey?,
    onAcknowledgeExplain: () -> Unit,
    onStartPlaying: () -> Unit,
    maxHeight: Dp?,
    collapsible: Boolean,
) {
    val reducedMotion = LocalReducedMotion.current
    val targetColor = when (phase) {
        TutorialPhase.COMPLETED -> MaterialTheme.colorScheme.tertiaryContainer
        TutorialPhase.EXPLAIN -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val cardColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 1.0f, stiffness = 380f),
        label = "socraticCardColor",
    )
    val frame = if (maxHeight == null) Modifier else Modifier.heightIn(max = maxHeight)
    Box(
        modifier = frame.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(FolioShapes.lg)
            .drawBehind { drawRect(cardColor) },
    ) {
        AnimatedContent(
            targetState = phase to step.titleKey,
            transitionSpec = {
                if (reducedMotion) fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                else fadeIn(spring(dampingRatio = 1.0f, stiffness = 460f)) togetherWith
                    fadeOut(spring(dampingRatio = 1.0f, stiffness = 560f))
            },
            label = "socraticCard",
        ) { (curPhase, _) ->
            if (collapsible && curPhase == TutorialPhase.FREE_FINISH) {
                FreeFinishInstructions(step)
                return@AnimatedContent
            }
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val textModifier = if (maxHeight == null) Modifier else {
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                }
                Column(
                    modifier = textModifier,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (curPhase) {
                        TutorialPhase.COMPLETED -> {
                            Text(
                                text = stringResource(R.string.tut_done_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = stringResource(R.string.tut_done_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                        TutorialPhase.EXPLAIN -> {
                            Text(
                                text = stringResource(R.string.tut_badge_rule),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            val ruleKey = step.explainKey ?: step.bodyKey
                            Text(
                                text = stringResource(TextKeyResolver.resolve(ruleKey)),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        TutorialPhase.ASK, TutorialPhase.FREE_FINISH -> {
                            Text(
                                text = if (curPhase == TutorialPhase.FREE_FINISH) {
                                    stringResource(R.string.tut_free_finish_badge)
                                } else {
                                    stringResource(R.string.tut_badge_question)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(TextKeyResolver.resolve(step.titleKey)),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(TextKeyResolver.resolve(step.bodyKey)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            AnimatedVisibility(
                                visible = nudgeKey != null,
                                enter = if (reducedMotion) fadeIn(tween(1)) else fadeIn() + expandVertically(),
                                exit = if (reducedMotion) fadeOut(tween(1)) else fadeOut() + shrinkVertically(),
                            ) {
                                nudgeKey?.let { key ->
                                    Surface(
                                        shape = FolioShapes.sm,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Text(
                                            text = stringResource(TextKeyResolver.resolve(key)),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (curPhase == TutorialPhase.EXPLAIN || curPhase == TutorialPhase.COMPLETED) {
                    val explain = curPhase == TutorialPhase.EXPLAIN
                    TactileKey3D(
                        onClick = if (explain) onAcknowledgeExplain else onStartPlaying,
                        faceColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        cornerRadius = 14.dp,
                        depth = 3.5.dp,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(if (explain) R.string.tut_btn_got_it else R.string.btn_start_playing),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FreeFinishInstructions(step: TutorialStep) {
    var reading by remember(step) { mutableStateOf(false) }
    val title = stringResource(TextKeyResolver.resolve(step.titleKey))
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable(role = Role.Button) { reading = true }
            .semantics {
                expand {
                    reading = true
                    true
                }
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.tut_free_finish_badge),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        ExposedDropdownMenuDefaults.TrailingIcon(expanded = reading)
    }
    if (reading) {
        FolioSheet(onDismiss = { reading = false }) { dismiss ->
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Text(stringResource(TextKeyResolver.resolve(step.bodyKey)), style = MaterialTheme.typography.bodyLarge)
            }
            TactileKey3D(
                onClick = dismiss,
                faceColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                depth = 3.dp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Text(stringResource(R.string.btn_close), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
