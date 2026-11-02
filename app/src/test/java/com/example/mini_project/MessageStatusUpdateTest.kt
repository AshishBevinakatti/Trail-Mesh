package com.example.mini_project

import com.example.mini_project.data.repository.MessageRepository
import com.example.mini_project.domain.model.MessageStatus
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageStatusUpdateTest {

    @Test
    fun updateMessageStatusPublishesUiRefreshEvent() = runBlocking {
        val repository = MessageRepository()
        val update = async(start = CoroutineStart.UNDISPATCHED) {
            repository.statusUpdates.first()
        }

        repository.updateMessageStatus("message-1", MessageStatus.DELIVERED)

        val event = withTimeout(1_000) { update.await() }
        assertEquals("message-1", event.messageId)
        assertEquals(MessageStatus.DELIVERED, event.status)
    }
}
