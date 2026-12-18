package com.bindasb.cloudglass.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bindasb.cloudglass.model.CloudProviderType
import com.bindasb.cloudglass.model.FileItem

data class ClipboardEntry(
    val item: FileItem,
    val sourceProvider: CloudProviderType? = null
) {
    val isCloud: Boolean get() = sourceProvider != null
}

object TransferClipboard {
    var entries by mutableStateOf<List<ClipboardEntry>>(emptyList())
        private set

    var isMove by mutableStateOf(false)
        private set

    val hasItems: Boolean get() = entries.isNotEmpty()
    val count: Int get() = entries.size

    fun setLocal(items: List<FileItem>, move: Boolean) {
        entries = items.map { ClipboardEntry(item = it, sourceProvider = null) }
        isMove = move
    }

    fun setCloud(items: List<FileItem>, provider: CloudProviderType, move: Boolean) {
        entries = items.map { ClipboardEntry(item = it, sourceProvider = provider) }
        isMove = move
    }

    fun clear() {
        entries = emptyList()
        isMove = false
    }

    fun summaryLabel(): String {
        if (entries.isEmpty()) return ""
        val first = entries.first()
        val src = first.sourceProvider?.displayName ?: "Storage"
        val verb = if (isMove) "Move" else "Paste"
        return "$verb ${entries.size} from $src"
    }
}
