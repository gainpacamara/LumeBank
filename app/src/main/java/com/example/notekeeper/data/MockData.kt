package com.example.notekeeper.data

/** Fixed demo data: contacts, billers and card defaults. */
object MockData {

    const val ACCOUNT_NUMBER = "8812 4096 3317"
    const val INTEREST_RATE_LABEL = "4.0% p.a. Daily Interest"
    const val CARD_METHOD = "Visa Debit •• 4821"

    val contacts = listOf(
        Contact("amelia", "Amelia Tan", "Maybank", "5140 •••• 2291"),
        Contact("hafiz", "Hafiz Rahman", "CIMB Bank", "7062 •••• 1180"),
        Contact("weijie", "Lim Wei Jie", "Public Bank", "3198 •••• 4402"),
        Contact("priya", "Priya Nair", "RHB Bank", "2140 •••• 7735"),
    )

    val billers = listOf("TNB", "Air Selangor", "Unifi", "Maxis", "Astro")

    val topUpSources = listOf("Maybank2u", "CIMB Clicks", "Public Bank", "RHB Now")

    /** Title of a pocket move. The version 2 database upgrade matches old moves by this text. */
    fun pocketMoveTitle(pocketName: String) = "Moved to $pocketName"

    /** The three pockets every account had before pockets were stored. Only the database upgrade uses them. */
    fun legacyPockets() = listOf(
        Pocket("travel", "Travel Pocket", "Tokyo, March 2027", 0, 800_000),
        Pocket("emergency", "Emergency Fund", "6 months of expenses", 0, 1_000_000),
        Pocket("laptop", "New Laptop", "MacBook for work", 0, 450_000),
    )

    fun card(holder: String) = CardState(
        holder = holder.uppercase(),
        number = "4571802245174821",
        expiry = "08/29",
        cvv = "317",
        mode = CardMode.DEBIT,
        frozen = false,
        dailyLimitSen = 150_000,
        payLaterLimitSen = 200_000,
        payLaterUsedSen = 0,
    )

    val notifications = listOf(
        AppNotification("Daily interest", "Top up to start earning 4.0% p.a., credited every day.", "8:00 AM"),
        AppNotification("Bill reminder", "Your TNB bill of RM 156.85 is due on 10 Dec.", "Yesterday"),
        AppNotification("Travel Pocket", "Your Tokyo pocket is ready. Tap Add to start saving.", "Mon"),
    )
}
