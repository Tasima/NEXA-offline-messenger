// Message - Basic message model used in adapters.
// Created by Siyabonga Popela Edited by Thanyani Nemukumbini.
// Date: 2025-09-04
package com.asylo.nexa.feature.chat

data class Message(
    val content: String,
    val isSentByUser: Boolean,
    val timestamp: Long
)

