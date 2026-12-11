package com.example.notekeeper.ui.theme

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.example.notekeeper.R
import com.example.notekeeper.data.Category
import com.example.notekeeper.data.PocketIcon

@get:DrawableRes
val Category.iconRes: Int
    get() = when (this) {
        Category.FOOD -> R.drawable.ic_food
        Category.BILLS -> R.drawable.ic_receipt
        Category.SHOPPING -> R.drawable.ic_bag
        Category.TRANSPORT -> R.drawable.ic_car
        Category.TRANSFER -> R.drawable.ic_transfer
        Category.SAVINGS -> R.drawable.ic_savings
        Category.INCOME -> R.drawable.ic_arrow_down
    }

/** Chart colour for money-out categories; income falls back to the brand colour. */
@get:ColorRes
val Category.colorRes: Int
    get() = when (this) {
        Category.FOOD -> R.color.cat_food
        Category.BILLS -> R.color.cat_bills
        Category.SHOPPING -> R.color.cat_shopping
        Category.TRANSPORT -> R.color.cat_transport
        Category.TRANSFER -> R.color.cat_transfer
        Category.SAVINGS -> R.color.cat_savings
        Category.INCOME -> R.color.brand_primary
    }

@get:DrawableRes
val PocketIcon.iconRes: Int
    get() = when (this) {
        PocketIcon.TRAVEL -> R.drawable.ic_flight
        PocketIcon.SHIELD -> R.drawable.ic_shield
        PocketIcon.LAPTOP -> R.drawable.ic_laptop
    }
