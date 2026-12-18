package com.bindasb.cloudglass.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bindasb.cloudglass.model.FileItem

object TransferClipboard {
    var items by mutableStateOf<List<FileItem>>(emptyList())
        private set

    var isMove by mutableStateOf(false)
        private set

    val hasItems: Boolean get() = items.isNotEmpty()
    val paths: List<String> get() = items.map { it.path }

    fun setLocal(selected: List<FileItem>, move: Boolean) {
        items = selected
        isMove = move
    }

    fun clear() {
        items = emptyList()
        isMove = false
    }

    fun summaryLabel(): String {
        if (items.isEmpty()) return ""
        val verb = if (isMove) "Move" else "Paste"
        return "$verb ${items.size} item${if (items.size == 1) "" else "s"} here"
    }
}
