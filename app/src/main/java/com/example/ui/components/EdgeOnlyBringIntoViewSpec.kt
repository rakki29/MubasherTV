package com.example.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec

@OptIn(ExperimentalFoundationApi::class)
object EdgeOnlyBringIntoViewSpec : BringIntoViewSpec {
  @Suppress("OVERRIDE_DEPRECATION")
  override val scrollAnimationSpec: AnimationSpec<Float> = tween(durationMillis = 80)

  override fun calculateScrollDistance(
    offset: Float,
    size: Float,
    containerSize: Float,
  ): Float {
    val trailingEdge = offset + size
    return when {
      // Keep the list completely still while the newly focused row is already fully visible.
      offset >= 0f && trailingEdge <= containerSize -> 0f
      // Item taller than viewport and spans both edges -> do not scroll.
      size > containerSize && offset < 0f && trailingEdge > containerSize -> 0f
      // Focused item clipped above top edge -> scroll up just enough to reveal its top edge.
      offset < 0f -> offset
      // Focused item reached/crossed bottom edge -> scroll down only enough to reveal its bottom edge.
      else -> trailingEdge - containerSize
    }
  }
}
