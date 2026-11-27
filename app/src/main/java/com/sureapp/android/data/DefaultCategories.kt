package com.sureapp.android.data

object DefaultCategories {
    fun defaults(): List<PurposeCategory> = listOf(
        PurposeCategory(
            id = "quick_look",
            name = "Quick look",
            emoji = "⚡",
            defaultMinutes = 2,
            presetMinutes = listOf(1, 2, 5),
            friction = FrictionConfig(waitSeconds = 5),
            requireFrictionOnExtend = false,
        ),
        PurposeCategory(
            id = "reply",
            name = "Reply",
            emoji = "💬",
            defaultMinutes = 5,
            presetMinutes = listOf(2, 5, 10),
            friction = FrictionConfig(),
            requireFrictionOnExtend = false,
        ),
        PurposeCategory(
            id = "study",
            name = "Study",
            emoji = "📚",
            defaultMinutes = 20,
            presetMinutes = listOf(10, 20, 45),
            friction = FrictionConfig(),
            requireFrictionOnExtend = false,
        ),
        PurposeCategory(
            id = "youtube",
            name = "YouTube",
            emoji = "▶️",
            defaultMinutes = 15,
            presetMinutes = listOf(5, 15, 30),
            friction = FrictionConfig(waitSeconds = 20),
            requireFrictionOnExtend = true,
        ),
        PurposeCategory(
            id = "just_bored",
            name = "Just bored",
            emoji = "⏳",
            defaultMinutes = 5,
            presetMinutes = listOf(3, 5, 10),
            friction = FrictionConfig(waitSeconds = 35, gibberishLength = 8),
            requireFrictionOnExtend = true,
        ),
        PurposeCategory(
            id = "something_else",
            name = "Something else",
            emoji = "✍️",
            defaultMinutes = 5,
            presetMinutes = listOf(2, 5, 15),
            friction = FrictionConfig(minReasonChars = 15),
            requireFrictionOnExtend = false,
            isCustomPurpose = true,
        ),
    )
}
