package com.aol.moneytracker.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.aol.moneytracker.domain.model.Category

/** A category's name in the app's language, or the name it was given when it is a custom one. */
@Composable
fun Category.label(): String = customName ?: stringResource(nameRes)

/** The name of the category with this id (a transaction only keeps the id). */
@Composable
fun categoryLabel(id: String): String =
    Category.find(id)?.customName ?: stringResource(Category.getCategoryNameRes(id))
