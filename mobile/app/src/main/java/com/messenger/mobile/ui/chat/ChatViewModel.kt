package com.messenger.mobile.ui.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.messenger.mobile.data.AppContainer
import com.messenger.mobile.data.MessageDto
import com.messenger.mobile.data.container
import com.messenger.mobile.data.toUserMessage
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class ChatViewModel(
    private val container: AppContainer,
    private val chatId: String,
    private val partnerId: String
) : ViewModel() {
    var messages by mutableStateOf<List<MessageDto>>(emptyList()); private set
    var input by mutableStateOf("")
    var error by mutableStateOf<String?>(null); private set

    init {
        viewModelScope.launch {
            container.repo.messagesFlow(chatId)
                .catch { error = it.toUserMessage() }
                .collect { list ->
                    messages = list
                    error = null
                    if (list.lastOrNull()?.senderId == partnerId) {
                        try {
                            container.repo.markRead(chatId)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) { /* Not critical */ }
                    }
                }
        }
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty()) return
        input = ""
        viewModelScope.launch {
            try {
                container.repo.sendMessage(chatId, partnerId, text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                input = text
                error = e.toUserMessage()
            }
        }
    }

    companion object {
        fun factory(chatId: String, partnerId: String) = viewModelFactory {
            initializer { ChatViewModel(container(), chatId, partnerId) }
        }
    }
}