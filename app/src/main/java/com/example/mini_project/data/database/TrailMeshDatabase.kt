package com.example.mini_project.data.database

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.mini_project.data.database.dao.AcknowledgementDao
import com.example.mini_project.data.database.dao.CheckpointDao
import com.example.mini_project.data.database.dao.ConversationReadDao
import com.example.mini_project.data.database.dao.ImageTransferDao
import com.example.mini_project.data.database.dao.MemberEventDao
import com.example.mini_project.data.database.dao.MessageDao
import com.example.mini_project.data.database.dao.PeerDao
import com.example.mini_project.data.database.dao.RouteDao
import com.example.mini_project.data.database.dao.SosIncidentDao
import com.example.mini_project.data.database.dao.TrekDao
import com.example.mini_project.data.database.entity.AcknowledgementEntity
import com.example.mini_project.data.database.entity.CheckpointCheckInEntity
import com.example.mini_project.data.database.entity.CheckpointEntity
import com.example.mini_project.data.database.entity.ImageChunkEntity
import com.example.mini_project.data.database.entity.ImageTransferEntity
import com.example.mini_project.data.database.entity.MemberEventEntity
import com.example.mini_project.data.database.entity.MessageEntity
import com.example.mini_project.data.database.entity.PeerEntity
import com.example.mini_project.data.database.entity.RouteEntity
import com.example.mini_project.data.database.entity.SosAckEntity
import com.example.mini_project.data.database.entity.SosIncidentEntity
import com.example.mini_project.data.database.entity.TrekEntity
import java.util.Locale

class TrailMeshDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        const val DATABASE_NAME = "trailmesh.db"
        const val DATABASE_VERSION = 4

        @Volatile
        private var INSTANCE: TrailMeshDatabase? = null

        fun getInstance(context: Context): TrailMeshDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: TrailMeshDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        // Treks Table
        db.execSQL(
            """
            CREATE TABLE treks (
                trekId TEXT PRIMARY KEY,
                trekName TEXT NOT NULL,
                creatorId TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                status TEXT NOT NULL,
                passkey TEXT,
                description TEXT NOT NULL DEFAULT '',
                privacyMode TEXT NOT NULL DEFAULT 'INVITE_ONLY',
                ownerId TEXT NOT NULL DEFAULT '',
                archived INTEGER NOT NULL DEFAULT 0
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_treks_archived ON treks(archived);")

        // Peers Table
        db.execSQL(
            """
            CREATE TABLE peers (
                peerId TEXT PRIMARY KEY,
                displayName TEXT NOT NULL,
                trekId TEXT,
                connectionState TEXT NOT NULL,
                lastSeen INTEGER NOT NULL,
                rssi INTEGER NOT NULL,
                batteryLevel INTEGER,
                bluetoothAddress TEXT
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_peers_trek ON peers(trekId);")
        db.execSQL("CREATE INDEX idx_peers_last_seen ON peers(lastSeen);")

        // Messages Table
        db.execSQL(
            """
            CREATE TABLE messages (
                messageId TEXT PRIMARY KEY,
                senderId TEXT NOT NULL,
                senderName TEXT NOT NULL,
                destinationId TEXT NOT NULL,
                trekId TEXT NOT NULL,
                type TEXT NOT NULL,
                payload TEXT NOT NULL,
                priority INTEGER NOT NULL,
                ttl INTEGER NOT NULL,
                createdAt INTEGER NOT NULL,
                status TEXT NOT NULL,
                retryCount INTEGER NOT NULL,
                hopCount INTEGER NOT NULL,
                isOutgoing INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_messages_trek ON messages(trekId);")
        db.execSQL("CREATE INDEX idx_messages_dest ON messages(destinationId);")
        db.execSQL("CREATE INDEX idx_messages_status ON messages(status);")
        db.execSQL("CREATE INDEX idx_messages_priority ON messages(priority);")

        // Routes Table
        db.execSQL(
            """
            CREATE TABLE routes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source TEXT NOT NULL,
                destination TEXT NOT NULL,
                pathJson TEXT NOT NULL,
                hopCount INTEGER NOT NULL,
                createdAt INTEGER NOT NULL,
                expiresAt INTEGER NOT NULL,
                isValid INTEGER NOT NULL,
                UNIQUE(source, destination)
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_routes_expires ON routes(expiresAt);")

        // Image Transfers Table
        db.execSQL(
            """
            CREATE TABLE image_transfers (
                transferId TEXT PRIMARY KEY,
                messageId TEXT NOT NULL,
                senderId TEXT NOT NULL,
                receiverId TEXT NOT NULL,
                trekId TEXT NOT NULL,
                totalChunks INTEGER NOT NULL,
                receivedChunks INTEGER NOT NULL,
                checksum TEXT NOT NULL,
                status TEXT NOT NULL,
                filePath TEXT,
                mimeType TEXT NOT NULL,
                totalBytes INTEGER NOT NULL,
                createdAt INTEGER NOT NULL
            );
            """.trimIndent()
        )

        // Image Chunks Table
        db.execSQL(
            """
            CREATE TABLE image_chunks (
                chunkId TEXT PRIMARY KEY,
                transferId TEXT NOT NULL,
                sequenceNumber INTEGER NOT NULL,
                totalChunks INTEGER NOT NULL,
                payload BLOB NOT NULL,
                checksum INTEGER NOT NULL,
                status TEXT NOT NULL,
                UNIQUE(transferId, sequenceNumber),
                FOREIGN KEY (transferId) REFERENCES image_transfers(transferId) ON DELETE CASCADE
            );
            """.trimIndent()
        )

        // Acknowledgements Table
        db.execSQL(
            """
            CREATE TABLE acknowledgements (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                messageId TEXT NOT NULL,
                senderId TEXT NOT NULL,
                receiverId TEXT NOT NULL,
                isEndToEnd INTEGER NOT NULL,
                status TEXT NOT NULL,
                timestamp INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_acks_msg ON acknowledgements(messageId);")

        createConversationReadsTable(db)
        createSosTables(db)
        createMemberEventTables(db)
        createCheckpointTables(db)
    }

    /**
     * Incremental upgrades only. Never drop user tables here: the old
     * implementation recreated the whole database on every version bump,
     * which erased chat history and saved peers.
     */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createConversationReadsTable(db)
            // Existing history predates read tracking. Mark it as already
            // seen so the first launch after the upgrade does not show every
            // old message as unread.
            val now = System.currentTimeMillis()
            db.execSQL(
                """
                INSERT OR IGNORE INTO conversation_reads (conversationId, lastReadAt)
                SELECT UPPER(TRIM(
                    CASE
                        WHEN UPPER(TRIM(destinationId)) = 'BROADCAST' THEN 'BROADCAST'
                        WHEN isOutgoing = 1 THEN destinationId
                        ELSE senderId
                    END
                )), ?
                FROM messages
                WHERE type IN ('TEXT', 'SOS', 'IMAGE_START')
                  AND TRIM(
                    CASE
                        WHEN UPPER(TRIM(destinationId)) = 'BROADCAST' THEN 'BROADCAST'
                        WHEN isOutgoing = 1 THEN destinationId
                        ELSE senderId
                    END
                  ) <> ''
                GROUP BY UPPER(TRIM(
                    CASE
                        WHEN UPPER(TRIM(destinationId)) = 'BROADCAST' THEN 'BROADCAST'
                        WHEN isOutgoing = 1 THEN destinationId
                        ELSE senderId
                    END
                ))
                """.trimIndent(),
                arrayOf<Any>(now)
            )
        }
        if (oldVersion < 3) {
            // Additive only. Existing messages, peers and keys are untouched.
            db.execSQL("ALTER TABLE treks ADD COLUMN description TEXT NOT NULL DEFAULT '';")
            db.execSQL("ALTER TABLE treks ADD COLUMN privacyMode TEXT NOT NULL DEFAULT 'INVITE_ONLY';")
            db.execSQL("ALTER TABLE treks ADD COLUMN ownerId TEXT NOT NULL DEFAULT '';")
            db.execSQL("ALTER TABLE treks ADD COLUMN archived INTEGER NOT NULL DEFAULT 0;")
            db.execSQL("UPDATE treks SET ownerId = creatorId WHERE ownerId = '';")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_treks_archived ON treks(archived);")
            createSosTables(db)
            createMemberEventTables(db)
            migrateReadMarkersToTrekScope(db)
        }
        if (oldVersion < 4) {
            createCheckpointTables(db)
        }
    }

    /**
     * Read markers used to be keyed only by peer. Convert each distinct
     * (trek, partner) pair into its own marker so one trek can never clear the
     * unread badge of another trek conversation. Historical rows are marked as
     * read at upgrade time, matching the existing v1->v2 behaviour.
     */
    private fun migrateReadMarkersToTrekScope(db: SQLiteDatabase) {
        val now = System.currentTimeMillis()
        db.execSQL(
            """
            INSERT OR IGNORE INTO conversation_reads (conversationId, lastReadAt)
            SELECT UPPER(TRIM(
                    CASE WHEN TRIM(trekId) = '' THEN 'DEFAULT_TREK' ELSE trekId END
                )) || '|' || UPPER(TRIM(
                    CASE
                        WHEN UPPER(TRIM(destinationId)) = 'BROADCAST' THEN 'BROADCAST'
                        WHEN isOutgoing = 1 THEN destinationId
                        ELSE senderId
                    END
                )), ?
            FROM messages
            WHERE type IN ('TEXT', 'SOS', 'IMAGE_START')
              AND TRIM(
                    CASE
                        WHEN UPPER(TRIM(destinationId)) = 'BROADCAST' THEN 'BROADCAST'
                        WHEN isOutgoing = 1 THEN destinationId
                        ELSE senderId
                    END
                  ) <> ''
            GROUP BY UPPER(TRIM(
                    CASE WHEN TRIM(trekId) = '' THEN 'DEFAULT_TREK' ELSE trekId END
                )), UPPER(TRIM(
                    CASE
                        WHEN UPPER(TRIM(destinationId)) = 'BROADCAST' THEN 'BROADCAST'
                        WHEN isOutgoing = 1 THEN destinationId
                        ELSE senderId
                    END
                ))
            """.trimIndent(),
            arrayOf<Any>(now)
        )
    }

    private fun createSosTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sos_incidents (
                sosId TEXT PRIMARY KEY,
                trekId TEXT NOT NULL,
                senderId TEXT NOT NULL,
                senderName TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                latitude REAL,
                longitude REAL,
                locationAccuracyMeters REAL,
                locationAgeMs INTEGER,
                message TEXT NOT NULL,
                status TEXT NOT NULL,
                escalationDeadline INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL,
                origin INTEGER NOT NULL,
                escalationBroadcastAt INTEGER
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sos_trek ON sos_incidents(trekId);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sos_sender ON sos_incidents(senderId);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sos_status ON sos_incidents(status);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sos_deadline ON sos_incidents(escalationDeadline);")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sos_acknowledgements (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                sosId TEXT NOT NULL,
                responderId TEXT NOT NULL,
                responderName TEXT NOT NULL,
                type TEXT NOT NULL,
                message TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                UNIQUE(sosId, responderId, type)
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sos_ack_sos ON sos_acknowledgements(sosId);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sos_ack_responder ON sos_acknowledgements(responderId);")
    }

    private fun createMemberEventTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS member_events (
                eventId TEXT PRIMARY KEY,
                trekId TEXT NOT NULL,
                actorId TEXT NOT NULL,
                actorName TEXT NOT NULL,
                type TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                lastSeen INTEGER,
                latitude REAL,
                longitude REAL,
                resolved INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_member_event_trek ON member_events(trekId);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_member_event_actor ON member_events(actorId);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_member_event_type ON member_events(type);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_member_event_time ON member_events(timestamp);")
    }

    private fun createConversationReadsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS conversation_reads (
                conversationId TEXT PRIMARY KEY,
                lastReadAt INTEGER NOT NULL
            );
            """.trimIndent()
        )
    }

    private fun createCheckpointTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS checkpoints (
                checkpointId TEXT PRIMARY KEY,
                trekId TEXT NOT NULL,
                sequenceNumber INTEGER NOT NULL,
                name TEXT NOT NULL,
                latitude REAL NOT NULL,
                longitude REAL NOT NULL,
                altitude REAL NOT NULL,
                radiusMeters REAL NOT NULL DEFAULT 20.0,
                creatorId TEXT NOT NULL,
                creatorName TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_checkpoint_trek ON checkpoints(trekId);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_checkpoint_seq ON checkpoints(sequenceNumber);")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS checkpoint_checkins (
                checkpointId TEXT NOT NULL,
                trekId TEXT NOT NULL,
                hikerId TEXT NOT NULL,
                hikerName TEXT NOT NULL,
                checkedInAt INTEGER NOT NULL,
                PRIMARY KEY(checkpointId, hikerId)
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_checkin_cp ON checkpoint_checkins(checkpointId);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_checkin_trek ON checkpoint_checkins(trekId);")
    }

    fun <T> withTransaction(block: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        return try {
            val result = block(db)
            db.setTransactionSuccessful()
            result
        } finally {
            db.endTransaction()
        }
    }

    val trekDao: TrekDao = object : TrekDao {
        override fun insertOrUpdate(trek: TrekEntity) {
            val values = ContentValues().apply {
                put("trekId", trek.trekId)
                put("trekName", trek.trekName)
                put("creatorId", trek.creatorId)
                put("createdAt", trek.createdAt)
                put("status", trek.status)
                put("passkey", trek.passkey)
                put("description", trek.description)
                put("privacyMode", trek.privacyMode)
                put("ownerId", trek.ownerId)
                put("archived", if (trek.archived) 1 else 0)
            }
            writableDatabase.insertWithOnConflict("treks", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }

        override fun getTrekById(trekId: String): TrekEntity? {
            val cursor = readableDatabase.query("treks", null, "trekId = ?", arrayOf(trekId), null, null, null)
            return cursor.use { if (it.moveToFirst()) cursorToTrek(it) else null }
        }

        override fun getAllTreks(): List<TrekEntity> {
            val list = mutableListOf<TrekEntity>()
            val cursor = readableDatabase.query("treks", null, null, null, null, null, "createdAt DESC")
            cursor.use { while (it.moveToNext()) list.add(cursorToTrek(it)) }
            return list
        }

        override fun deleteTrek(trekId: String) {
            writableDatabase.delete("treks", "trekId = ?", arrayOf(trekId))
        }

        private fun cursorToTrek(c: Cursor) = TrekEntity(
            trekId = c.getString(c.getColumnIndexOrThrow("trekId")),
            trekName = c.getString(c.getColumnIndexOrThrow("trekName")),
            creatorId = c.getString(c.getColumnIndexOrThrow("creatorId")),
            createdAt = c.getLong(c.getColumnIndexOrThrow("createdAt")),
            status = c.getString(c.getColumnIndexOrThrow("status")),
            passkey = if (c.isNull(c.getColumnIndexOrThrow("passkey"))) null else c.getString(c.getColumnIndexOrThrow("passkey")),
            description = c.getString(c.getColumnIndexOrThrow("description")),
            privacyMode = c.getString(c.getColumnIndexOrThrow("privacyMode")),
            ownerId = c.getString(c.getColumnIndexOrThrow("ownerId")),
            archived = c.getInt(c.getColumnIndexOrThrow("archived")) == 1
        )
    }

    val peerDao: PeerDao = object : PeerDao {
        override fun insertOrUpdate(peer: PeerEntity) {
            val values = ContentValues().apply {
                put("peerId", peer.peerId)
                put("displayName", peer.displayName)
                put("trekId", peer.trekId)
                put("connectionState", peer.connectionState)
                put("lastSeen", peer.lastSeen)
                put("rssi", peer.rssi)
                put("batteryLevel", peer.batteryLevel)
                put("bluetoothAddress", peer.bluetoothAddress)
            }
            writableDatabase.insertWithOnConflict("peers", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }

        override fun getPeerById(peerId: String): PeerEntity? {
            val cursor = readableDatabase.query("peers", null, "peerId = ?", arrayOf(peerId), null, null, null)
            return cursor.use { if (it.moveToFirst()) cursorToPeer(it) else null }
        }

        override fun getAllPeers(): List<PeerEntity> {
            val list = mutableListOf<PeerEntity>()
            val cursor = readableDatabase.query("peers", null, null, null, null, null, "lastSeen DESC")
            cursor.use { while (it.moveToNext()) list.add(cursorToPeer(it)) }
            return list
        }

        override fun getPeersByTrek(trekId: String): List<PeerEntity> {
            val list = mutableListOf<PeerEntity>()
            val cursor = readableDatabase.query("peers", null, "trekId = ?", arrayOf(trekId), null, null, "lastSeen DESC")
            cursor.use { while (it.moveToNext()) list.add(cursorToPeer(it)) }
            return list
        }

        override fun updateConnectionState(peerId: String, state: String) {
            val values = ContentValues().apply { put("connectionState", state) }
            writableDatabase.update("peers", values, "peerId = ?", arrayOf(peerId))
        }

        override fun updateLastSeen(peerId: String, lastSeen: Long, rssi: Int) {
            val values = ContentValues().apply {
                put("lastSeen", lastSeen)
                put("rssi", rssi)
            }
            writableDatabase.update("peers", values, "peerId = ?", arrayOf(peerId))
        }

        override fun deletePeer(peerId: String) {
            writableDatabase.delete("peers", "peerId = ?", arrayOf(peerId))
        }

        override fun deleteAllPeers() {
            writableDatabase.delete("peers", null, null)
        }

        private fun cursorToPeer(c: Cursor) = PeerEntity(
            peerId = c.getString(c.getColumnIndexOrThrow("peerId")),
            displayName = c.getString(c.getColumnIndexOrThrow("displayName")),
            trekId = if (c.isNull(c.getColumnIndexOrThrow("trekId"))) null else c.getString(c.getColumnIndexOrThrow("trekId")),
            connectionState = c.getString(c.getColumnIndexOrThrow("connectionState")),
            lastSeen = c.getLong(c.getColumnIndexOrThrow("lastSeen")),
            rssi = c.getInt(c.getColumnIndexOrThrow("rssi")),
            batteryLevel = if (c.isNull(c.getColumnIndexOrThrow("batteryLevel"))) null else c.getInt(c.getColumnIndexOrThrow("batteryLevel")),
            bluetoothAddress = if (c.isNull(c.getColumnIndexOrThrow("bluetoothAddress"))) null else c.getString(c.getColumnIndexOrThrow("bluetoothAddress"))
        )
    }

    val messageDao: MessageDao = object : MessageDao {
        override fun insertOrUpdate(message: MessageEntity) {
            val values = ContentValues().apply {
                put("messageId", message.messageId)
                put("senderId", message.senderId)
                put("senderName", message.senderName)
                put("destinationId", message.destinationId)
                put("trekId", message.trekId)
                put("type", message.type)
                put("payload", message.payload)
                put("priority", message.priority)
                put("ttl", message.ttl)
                put("createdAt", message.createdAt)
                put("status", message.status)
                put("retryCount", message.retryCount)
                put("hopCount", message.hopCount)
                put("isOutgoing", if (message.isOutgoing) 1 else 0)
            }
            writableDatabase.insertWithOnConflict("messages", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }

        override fun getMessageById(messageId: String): MessageEntity? {
            val cursor = readableDatabase.query("messages", null, "messageId = ?", arrayOf(messageId), null, null, null)
            return cursor.use { if (it.moveToFirst()) cursorToMessage(it) else null }
        }

        override fun getAllMessages(): List<MessageEntity> {
            val list = mutableListOf<MessageEntity>()
            val cursor = readableDatabase.query("messages", null, null, null, null, null, "createdAt ASC")
            cursor.use { while (it.moveToNext()) list.add(cursorToMessage(it)) }
            return list
        }

        override fun getMessagesForConversation(peerId: String, localNodeId: String): List<MessageEntity> {
            val list = mutableListOf<MessageEntity>()
            // Direct conversations only: broadcast traffic belongs to its own
            // thread and must not leak into every peer's history.
            val sql = """
                SELECT * FROM messages
                WHERE type IN ('TEXT', 'SOS', 'IMAGE_START')
                  AND (
                    (TRIM(destinationId) = TRIM(?) COLLATE NOCASE
                        AND TRIM(senderId) = TRIM(?) COLLATE NOCASE)
                    OR
                    (TRIM(destinationId) = TRIM(?) COLLATE NOCASE
                        AND TRIM(senderId) = TRIM(?) COLLATE NOCASE)
                  )
                ORDER BY createdAt ASC
            """.trimIndent()
            val cursor = readableDatabase.rawQuery(sql, arrayOf(peerId, localNodeId, localNodeId, peerId))
            cursor.use { while (it.moveToNext()) list.add(cursorToMessage(it)) }
            return list
        }

        override fun getMessagesForTrekConversation(
            trekId: String,
            peerId: String,
            localNodeId: String
        ): List<MessageEntity> {
            val list = mutableListOf<MessageEntity>()
            val general = com.example.mini_project.domain.model.Message.isGeneralTrek(trekId)
            val trekPredicate = if (general) {
                "(TRIM(trekId) = '' OR UPPER(TRIM(trekId)) = 'DEFAULT_TREK')"
            } else {
                "UPPER(TRIM(trekId)) = UPPER(TRIM(?))"
            }
            val baseArgs = mutableListOf<String>()
            if (!general) baseArgs.add(trekId)
            baseArgs.addAll(listOf(peerId, localNodeId, localNodeId, peerId))
            val sql = """
                SELECT * FROM messages
                WHERE type IN ('TEXT', 'SOS', 'IMAGE_START')
                  AND $trekPredicate
                  AND (
                    (TRIM(destinationId) = TRIM(?) COLLATE NOCASE
                        AND TRIM(senderId) = TRIM(?) COLLATE NOCASE)
                    OR
                    (TRIM(destinationId) = TRIM(?) COLLATE NOCASE
                        AND TRIM(senderId) = TRIM(?) COLLATE NOCASE)
                  )
                ORDER BY createdAt ASC
            """.trimIndent()
            val cursor = readableDatabase.rawQuery(sql, baseArgs.toTypedArray())
            cursor.use { while (it.moveToNext()) list.add(cursorToMessage(it)) }
            return list
        }

        override fun getQueuedMessages(): List<MessageEntity> {
            val list = mutableListOf<MessageEntity>()
            val cursor = readableDatabase.query("messages", null, "status = 'QUEUED'", null, null, null, "priority DESC, createdAt ASC")
            cursor.use { while (it.moveToNext()) list.add(cursorToMessage(it)) }
            return list
        }

        override fun getPendingRetryMessages(maxRetries: Int): List<MessageEntity> {
            val list = mutableListOf<MessageEntity>()
            // QUEUED/RETRYING: no route or GATT failed. SENDING/FORWARDED: radio
            // accepted but no E2E ACK yet -> retry after timeout (filtered by age
            // in StoreAndForwardEngine to avoid instant duplicate storms).
            // Include retryCount == maxRetries so the engine can observe the
            // exhausted budget and mark the message FAILED; with "<" that branch
            // was unreachable and messages stayed RETRYING forever.
            val cursor = readableDatabase.query(
                "messages",
                null,
                "(status = 'QUEUED' OR status = 'RETRYING' OR status = 'SENDING' OR status = 'FORWARDED') AND retryCount <= ?",
                arrayOf(maxRetries.toString()),
                null,
                null,
                "priority DESC, createdAt ASC"
            )
            cursor.use { while (it.moveToNext()) list.add(cursorToMessage(it)) }
            return list
        }

        override fun updateMessageStatus(messageId: String, status: String, retryIncrement: Boolean) {
            // DELIVERED is terminal. FAILED is terminal except for a late E2E
            // ACK that proves the peer actually saved the message. Enforcing
            // this in SQL closes the race where a slow GATT/relay callback
            // overwrote DELIVERED with SENDING/RETRYING minutes later.
            val guard = "WHERE messageId = ? AND (" +
                "status NOT IN ('DELIVERED','FAILED') OR ? = 'DELIVERED' OR " +
                "(status = 'FAILED' AND ? = 'FAILED'))"
            val sql = if (retryIncrement) {
                "UPDATE messages SET status = ?, retryCount = retryCount + 1 $guard"
            } else {
                "UPDATE messages SET status = ? $guard"
            }
            writableDatabase.execSQL(sql, arrayOf(status, messageId, status, status))
        }

        override fun resetMessageForRetry(messageId: String) {
            writableDatabase.execSQL(
                "UPDATE messages SET status = 'QUEUED', retryCount = 0 WHERE messageId = ?",
                arrayOf(messageId)
            )
        }

        override fun deleteMessage(messageId: String) {
            writableDatabase.delete("messages", "messageId = ?", arrayOf(messageId))
        }

        private fun cursorToMessage(c: Cursor) = MessageEntity(
            messageId = c.getString(c.getColumnIndexOrThrow("messageId")),
            senderId = c.getString(c.getColumnIndexOrThrow("senderId")),
            senderName = c.getString(c.getColumnIndexOrThrow("senderName")),
            destinationId = c.getString(c.getColumnIndexOrThrow("destinationId")),
            trekId = c.getString(c.getColumnIndexOrThrow("trekId")),
            type = c.getString(c.getColumnIndexOrThrow("type")),
            payload = c.getString(c.getColumnIndexOrThrow("payload")),
            priority = c.getInt(c.getColumnIndexOrThrow("priority")),
            ttl = c.getInt(c.getColumnIndexOrThrow("ttl")),
            createdAt = c.getLong(c.getColumnIndexOrThrow("createdAt")),
            status = c.getString(c.getColumnIndexOrThrow("status")),
            retryCount = c.getInt(c.getColumnIndexOrThrow("retryCount")),
            hopCount = c.getInt(c.getColumnIndexOrThrow("hopCount")),
            isOutgoing = c.getInt(c.getColumnIndexOrThrow("isOutgoing")) == 1
        )
    }

    val conversationReadDao: ConversationReadDao = object : ConversationReadDao {
        override fun getLastReadAt(conversationId: String): Long? {
            val key = normalizeConversationId(conversationId)
            val cursor = readableDatabase.query(
                "conversation_reads",
                arrayOf("lastReadAt"),
                "conversationId = ?",
                arrayOf(key),
                null,
                null,
                null
            )
            return cursor.use { if (it.moveToFirst()) it.getLong(0) else null }
        }

        override fun getAllReads(): Map<String, Long> {
            val reads = LinkedHashMap<String, Long>()
            val cursor = readableDatabase.query(
                "conversation_reads",
                arrayOf("conversationId", "lastReadAt"),
                null,
                null,
                null,
                null,
                null
            )
            cursor.use {
                while (it.moveToNext()) {
                    reads[it.getString(0)] = it.getLong(1)
                }
            }
            return reads
        }

        override fun markRead(conversationId: String, timestamp: Long) {
            val values = ContentValues().apply {
                put("conversationId", normalizeConversationId(conversationId))
                put("lastReadAt", timestamp)
            }
            writableDatabase.insertWithOnConflict(
                "conversation_reads",
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }

        private fun normalizeConversationId(id: String): String =
            id.trim().uppercase(Locale.ROOT)
    }

    val routeDao: RouteDao = object : RouteDao {
        override fun insertOrUpdate(route: RouteEntity) {
            val values = ContentValues().apply {
                put("source", route.source)
                put("destination", route.destination)
                put("pathJson", route.pathJson)
                put("hopCount", route.hopCount)
                put("createdAt", route.createdAt)
                put("expiresAt", route.expiresAt)
                put("isValid", if (route.isValid) 1 else 0)
            }
            writableDatabase.insertWithOnConflict("routes", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }

        override fun getRoute(source: String, destination: String): RouteEntity? {
            val cursor = readableDatabase.query(
                "routes",
                null,
                "source = ? AND destination = ? AND isValid = 1",
                arrayOf(source, destination),
                null,
                null,
                null
            )
            return cursor.use { if (it.moveToFirst()) cursorToRoute(it) else null }
        }

        override fun getAllValidRoutes(currentTime: Long): List<RouteEntity> {
            val list = mutableListOf<RouteEntity>()
            val cursor = readableDatabase.query(
                "routes",
                null,
                "isValid = 1 AND expiresAt > ?",
                arrayOf(currentTime.toString()),
                null,
                null,
                "hopCount ASC"
            )
            cursor.use { while (it.moveToNext()) list.add(cursorToRoute(it)) }
            return list
        }

        override fun invalidateRoute(source: String, destination: String) {
            val values = ContentValues().apply { put("isValid", 0) }
            writableDatabase.update("routes", values, "source = ? AND destination = ?", arrayOf(source, destination))
        }

        override fun invalidateAllRoutesThroughNode(nodeId: String) {
            val cursor = readableDatabase.query("routes", null, "isValid = 1", null, null, null, null)
            cursor.use {
                while (it.moveToNext()) {
                    val path = it.getString(it.getColumnIndexOrThrow("pathJson"))
                    if (path.contains(nodeId)) {
                        val src = it.getString(it.getColumnIndexOrThrow("source"))
                        val dst = it.getString(it.getColumnIndexOrThrow("destination"))
                        invalidateRoute(src, dst)
                    }
                }
            }
        }

        override fun deleteExpiredRoutes(currentTime: Long) {
            writableDatabase.delete("routes", "expiresAt <= ?", arrayOf(currentTime.toString()))
        }

        private fun cursorToRoute(c: Cursor) = RouteEntity(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            source = c.getString(c.getColumnIndexOrThrow("source")),
            destination = c.getString(c.getColumnIndexOrThrow("destination")),
            pathJson = c.getString(c.getColumnIndexOrThrow("pathJson")),
            hopCount = c.getInt(c.getColumnIndexOrThrow("hopCount")),
            createdAt = c.getLong(c.getColumnIndexOrThrow("createdAt")),
            expiresAt = c.getLong(c.getColumnIndexOrThrow("expiresAt")),
            isValid = c.getInt(c.getColumnIndexOrThrow("isValid")) == 1
        )
    }

    val imageTransferDao: ImageTransferDao = object : ImageTransferDao {
        override fun insertTransfer(transfer: ImageTransferEntity) {
            val values = ContentValues().apply {
                put("transferId", transfer.transferId)
                put("messageId", transfer.messageId)
                put("senderId", transfer.senderId)
                put("receiverId", transfer.receiverId)
                put("trekId", transfer.trekId)
                put("totalChunks", transfer.totalChunks)
                put("receivedChunks", transfer.receivedChunks)
                put("checksum", transfer.checksum)
                put("status", transfer.status)
                put("filePath", transfer.filePath)
                put("mimeType", transfer.mimeType)
                put("totalBytes", transfer.totalBytes)
                put("createdAt", transfer.createdAt)
            }
            writableDatabase.insertWithOnConflict("image_transfers", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }

        override fun updateTransferStatus(transferId: String, status: String, receivedChunks: Int) {
            val values = ContentValues().apply {
                put("status", status)
                put("receivedChunks", receivedChunks)
            }
            writableDatabase.update("image_transfers", values, "transferId = ?", arrayOf(transferId))
        }

        override fun getTransferById(transferId: String): ImageTransferEntity? {
            val cursor = readableDatabase.query("image_transfers", null, "transferId = ?", arrayOf(transferId), null, null, null)
            return cursor.use { if (it.moveToFirst()) cursorToTransfer(it) else null }
        }

        override fun getAllTransfers(): List<ImageTransferEntity> {
            val list = mutableListOf<ImageTransferEntity>()
            val cursor = readableDatabase.query("image_transfers", null, null, null, null, null, "createdAt DESC")
            cursor.use { while (it.moveToNext()) list.add(cursorToTransfer(it)) }
            return list
        }

        override fun insertChunk(chunk: ImageChunkEntity) {
            val values = ContentValues().apply {
                put("chunkId", chunk.chunkId)
                put("transferId", chunk.transferId)
                put("sequenceNumber", chunk.sequenceNumber)
                put("totalChunks", chunk.totalChunks)
                put("payload", chunk.payload)
                put("checksum", chunk.checksum)
                put("status", chunk.status)
            }
            writableDatabase.insertWithOnConflict("image_chunks", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }

        override fun getChunksForTransfer(transferId: String): List<ImageChunkEntity> {
            val list = mutableListOf<ImageChunkEntity>()
            val cursor = readableDatabase.query("image_chunks", null, "transferId = ?", arrayOf(transferId), null, null, "sequenceNumber ASC")
            cursor.use { while (it.moveToNext()) list.add(cursorToChunk(it)) }
            return list
        }

        override fun getReceivedChunkIndices(transferId: String): List<Int> {
            val list = mutableListOf<Int>()
            val cursor = readableDatabase.query("image_chunks", arrayOf("sequenceNumber"), "transferId = ?", arrayOf(transferId), null, null, "sequenceNumber ASC")
            cursor.use { while (it.moveToNext()) list.add(it.getInt(0)) }
            return list
        }

        override fun deleteChunks(transferId: String) {
            writableDatabase.delete("image_chunks", "transferId = ?", arrayOf(transferId))
        }

        private fun cursorToTransfer(c: Cursor) = ImageTransferEntity(
            transferId = c.getString(c.getColumnIndexOrThrow("transferId")),
            messageId = c.getString(c.getColumnIndexOrThrow("messageId")),
            senderId = c.getString(c.getColumnIndexOrThrow("senderId")),
            receiverId = c.getString(c.getColumnIndexOrThrow("receiverId")),
            trekId = c.getString(c.getColumnIndexOrThrow("trekId")),
            totalChunks = c.getInt(c.getColumnIndexOrThrow("totalChunks")),
            receivedChunks = c.getInt(c.getColumnIndexOrThrow("receivedChunks")),
            checksum = c.getString(c.getColumnIndexOrThrow("checksum")),
            status = c.getString(c.getColumnIndexOrThrow("status")),
            filePath = if (c.isNull(c.getColumnIndexOrThrow("filePath"))) null else c.getString(c.getColumnIndexOrThrow("filePath")),
            mimeType = c.getString(c.getColumnIndexOrThrow("mimeType")),
            totalBytes = c.getLong(c.getColumnIndexOrThrow("totalBytes")),
            createdAt = c.getLong(c.getColumnIndexOrThrow("createdAt"))
        )

        private fun cursorToChunk(c: Cursor) = ImageChunkEntity(
            chunkId = c.getString(c.getColumnIndexOrThrow("chunkId")),
            transferId = c.getString(c.getColumnIndexOrThrow("transferId")),
            sequenceNumber = c.getInt(c.getColumnIndexOrThrow("sequenceNumber")),
            totalChunks = c.getInt(c.getColumnIndexOrThrow("totalChunks")),
            payload = c.getBlob(c.getColumnIndexOrThrow("payload")),
            checksum = c.getLong(c.getColumnIndexOrThrow("checksum")),
            status = c.getString(c.getColumnIndexOrThrow("status"))
        )
    }

    val acknowledgementDao: AcknowledgementDao = object : AcknowledgementDao {
        override fun insert(ack: AcknowledgementEntity) {
            val values = ContentValues().apply {
                put("messageId", ack.messageId)
                put("senderId", ack.senderId)
                put("receiverId", ack.receiverId)
                put("isEndToEnd", if (ack.isEndToEnd) 1 else 0)
                put("status", ack.status)
                put("timestamp", ack.timestamp)
            }
            writableDatabase.insert("acknowledgements", null, values)
        }

        override fun getAcksForMessage(messageId: String): List<AcknowledgementEntity> {
            val list = mutableListOf<AcknowledgementEntity>()
            val cursor = readableDatabase.query("acknowledgements", null, "messageId = ?", arrayOf(messageId), null, null, "timestamp ASC")
            cursor.use {
                while (it.moveToNext()) {
                    list.add(
                        AcknowledgementEntity(
                            id = it.getLong(it.getColumnIndexOrThrow("id")),
                            messageId = it.getString(it.getColumnIndexOrThrow("messageId")),
                            senderId = it.getString(it.getColumnIndexOrThrow("senderId")),
                            receiverId = it.getString(it.getColumnIndexOrThrow("receiverId")),
                            isEndToEnd = it.getInt(it.getColumnIndexOrThrow("isEndToEnd")) == 1,
                            status = it.getString(it.getColumnIndexOrThrow("status")),
                            timestamp = it.getLong(it.getColumnIndexOrThrow("timestamp"))
                        )
                    )
                }
            }
            return list
        }
    }

    val sosIncidentDao: SosIncidentDao = object : SosIncidentDao {
        override fun insertOrUpdate(incident: SosIncidentEntity) {
            val values = ContentValues().apply {
                put("sosId", incident.sosId)
                put("trekId", incident.trekId)
                put("senderId", incident.senderId)
                put("senderName", incident.senderName)
                put("createdAt", incident.createdAt)
                put("latitude", incident.latitude)
                put("longitude", incident.longitude)
                put("locationAccuracyMeters", incident.locationAccuracyMeters)
                put("locationAgeMs", incident.locationAgeMs)
                put("message", incident.message)
                put("status", incident.status)
                put("escalationDeadline", incident.escalationDeadline)
                put("updatedAt", incident.updatedAt)
                put("origin", if (incident.origin) 1 else 0)
                put("escalationBroadcastAt", incident.escalationBroadcastAt)
            }
            writableDatabase.insertWithOnConflict(
                "sos_incidents", null, values, SQLiteDatabase.CONFLICT_REPLACE
            )
        }

        override fun getIncident(sosId: String): SosIncidentEntity? {
            val cursor = readableDatabase.query(
                "sos_incidents", null, "sosId = ?", arrayOf(sosId), null, null, null
            )
            return cursor.use { if (it.moveToFirst()) cursorToSos(it) else null }
        }

        override fun getAllIncidents(): List<SosIncidentEntity> =
            querySos(null, null)

        override fun getOpenIncidents(): List<SosIncidentEntity> =
            querySos("status IN ('ACTIVE','ESCALATED')", null)

        override fun getIncidentsForTrek(trekId: String): List<SosIncidentEntity> =
            querySos("trekId = ?", arrayOf(trekId))

        private fun querySos(selection: String?, args: Array<String>?): List<SosIncidentEntity> {
            val list = mutableListOf<SosIncidentEntity>()
            val cursor = readableDatabase.query(
                "sos_incidents", null, selection, args, null, null, "createdAt DESC"
            )
            cursor.use { while (it.moveToNext()) list.add(cursorToSos(it)) }
            return list
        }

        override fun insertAck(ack: SosAckEntity): Boolean {
            val values = ContentValues().apply {
                put("sosId", ack.sosId)
                put("responderId", ack.responderId)
                put("responderName", ack.responderName)
                put("type", ack.type)
                put("message", ack.message)
                put("timestamp", ack.timestamp)
            }
            return writableDatabase.insertWithOnConflict(
                "sos_acknowledgements", null, values, SQLiteDatabase.CONFLICT_IGNORE
            ) != -1L
        }

        override fun getAcks(sosId: String): List<SosAckEntity> {
            val list = mutableListOf<SosAckEntity>()
            val cursor = readableDatabase.query(
                "sos_acknowledgements", null, "sosId = ?", arrayOf(sosId), null, null, "timestamp ASC"
            )
            cursor.use { while (it.moveToNext()) list.add(cursorToAck(it)) }
            return list
        }

        override fun getExplicitAckCount(sosId: String): Int {
            val cursor = readableDatabase.rawQuery(
                "SELECT COUNT(DISTINCT responderId) FROM sos_acknowledgements WHERE sosId = ?",
                arrayOf(sosId)
            )
            return cursor.use { if (it.moveToFirst()) it.getInt(0) else 0 }
        }

        private fun cursorToSos(c: Cursor) = SosIncidentEntity(
            sosId = c.getString(c.getColumnIndexOrThrow("sosId")),
            trekId = c.getString(c.getColumnIndexOrThrow("trekId")),
            senderId = c.getString(c.getColumnIndexOrThrow("senderId")),
            senderName = c.getString(c.getColumnIndexOrThrow("senderName")),
            createdAt = c.getLong(c.getColumnIndexOrThrow("createdAt")),
            latitude = if (c.isNull(c.getColumnIndexOrThrow("latitude"))) null else c.getDouble(c.getColumnIndexOrThrow("latitude")),
            longitude = if (c.isNull(c.getColumnIndexOrThrow("longitude"))) null else c.getDouble(c.getColumnIndexOrThrow("longitude")),
            locationAccuracyMeters = if (c.isNull(c.getColumnIndexOrThrow("locationAccuracyMeters"))) null else c.getFloat(c.getColumnIndexOrThrow("locationAccuracyMeters")),
            locationAgeMs = if (c.isNull(c.getColumnIndexOrThrow("locationAgeMs"))) null else c.getLong(c.getColumnIndexOrThrow("locationAgeMs")),
            message = c.getString(c.getColumnIndexOrThrow("message")),
            status = c.getString(c.getColumnIndexOrThrow("status")),
            escalationDeadline = c.getLong(c.getColumnIndexOrThrow("escalationDeadline")),
            updatedAt = c.getLong(c.getColumnIndexOrThrow("updatedAt")),
            origin = c.getInt(c.getColumnIndexOrThrow("origin")) == 1,
            escalationBroadcastAt = if (c.isNull(c.getColumnIndexOrThrow("escalationBroadcastAt"))) null else c.getLong(c.getColumnIndexOrThrow("escalationBroadcastAt"))
        )

        private fun cursorToAck(c: Cursor) = SosAckEntity(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            sosId = c.getString(c.getColumnIndexOrThrow("sosId")),
            responderId = c.getString(c.getColumnIndexOrThrow("responderId")),
            responderName = c.getString(c.getColumnIndexOrThrow("responderName")),
            type = c.getString(c.getColumnIndexOrThrow("type")),
            message = c.getString(c.getColumnIndexOrThrow("message")),
            timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp"))
        )
    }

    val memberEventDao: MemberEventDao = object : MemberEventDao {
        override fun insert(event: MemberEventEntity): Boolean {
            val values = ContentValues().apply {
                put("eventId", event.eventId)
                put("trekId", event.trekId)
                put("actorId", event.actorId)
                put("actorName", event.actorName)
                put("type", event.type)
                put("timestamp", event.timestamp)
                put("lastSeen", event.lastSeen)
                put("latitude", event.latitude)
                put("longitude", event.longitude)
                put("resolved", if (event.resolved) 1 else 0)
            }
            return writableDatabase.insertWithOnConflict(
                "member_events", null, values, SQLiteDatabase.CONFLICT_IGNORE
            ) != -1L
        }

        override fun getEvent(eventId: String): MemberEventEntity? {
            val cursor = readableDatabase.query(
                "member_events", null, "eventId = ?", arrayOf(eventId), null, null, null
            )
            return cursor.use { if (it.moveToFirst()) cursorToEvent(it) else null }
        }

        override fun getAllEvents(): List<MemberEventEntity> = queryEvents(null, null)

        override fun getEventsForTrek(trekId: String): List<MemberEventEntity> =
            queryEvents("trekId = ?", arrayOf(trekId))

        override fun getOpenDisconnectEvent(trekId: String, actorId: String): MemberEventEntity? {
            val cursor = readableDatabase.query(
                "member_events", null,
                "trekId = ? AND actorId = ? AND type = 'DISCONNECTED' AND resolved = 0",
                arrayOf(trekId, actorId), null, null, "timestamp DESC"
            )
            return cursor.use { if (it.moveToFirst()) cursorToEvent(it) else null }
        }

        override fun resolveDisconnectEvents(trekId: String, actorId: String, timestamp: Long) {
            val values = ContentValues().apply { put("resolved", 1) }
            writableDatabase.update(
                "member_events", values,
                "trekId = ? AND actorId = ? AND type = 'DISCONNECTED' AND resolved = 0",
                arrayOf(trekId, actorId)
            )
        }

        private fun queryEvents(selection: String?, args: Array<String>?): List<MemberEventEntity> {
            val list = mutableListOf<MemberEventEntity>()
            val cursor = readableDatabase.query(
                "member_events", null, selection, args, null, null, "timestamp DESC"
            )
            cursor.use { while (it.moveToNext()) list.add(cursorToEvent(it)) }
            return list
        }

        private fun cursorToEvent(c: Cursor) = MemberEventEntity(
            eventId = c.getString(c.getColumnIndexOrThrow("eventId")),
            trekId = c.getString(c.getColumnIndexOrThrow("trekId")),
            actorId = c.getString(c.getColumnIndexOrThrow("actorId")),
            actorName = c.getString(c.getColumnIndexOrThrow("actorName")),
            type = c.getString(c.getColumnIndexOrThrow("type")),
            timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp")),
            lastSeen = if (c.isNull(c.getColumnIndexOrThrow("lastSeen"))) null else c.getLong(c.getColumnIndexOrThrow("lastSeen")),
            latitude = if (c.isNull(c.getColumnIndexOrThrow("latitude"))) null else c.getDouble(c.getColumnIndexOrThrow("latitude")),
            longitude = if (c.isNull(c.getColumnIndexOrThrow("longitude"))) null else c.getDouble(c.getColumnIndexOrThrow("longitude")),
            resolved = c.getInt(c.getColumnIndexOrThrow("resolved")) == 1
        )
    }

    val checkpointDao: CheckpointDao = object : CheckpointDao {
        override fun insertOrUpdateCheckpoint(checkpoint: CheckpointEntity) {
            val values = ContentValues().apply {
                put("checkpointId", checkpoint.checkpointId)
                put("trekId", checkpoint.trekId)
                put("sequenceNumber", checkpoint.sequenceNumber)
                put("name", checkpoint.name)
                put("latitude", checkpoint.latitude)
                put("longitude", checkpoint.longitude)
                put("altitude", checkpoint.altitude)
                put("radiusMeters", checkpoint.radiusMeters)
                put("creatorId", checkpoint.creatorId)
                put("creatorName", checkpoint.creatorName)
                put("createdAt", checkpoint.createdAt)
            }
            writableDatabase.insertWithOnConflict("checkpoints", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }

        override fun getCheckpointsForTrek(trekId: String): List<CheckpointEntity> {
            val list = mutableListOf<CheckpointEntity>()
            val cursor = readableDatabase.query(
                "checkpoints", null, "trekId = ?", arrayOf(trekId),
                null, null, "sequenceNumber ASC"
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToCheckpoint(it))
                }
            }
            return list
        }

        override fun getCheckpointById(checkpointId: String): CheckpointEntity? {
            val cursor = readableDatabase.query(
                "checkpoints", null, "checkpointId = ?", arrayOf(checkpointId),
                null, null, null
            )
            return cursor.use { if (it.moveToFirst()) cursorToCheckpoint(it) else null }
        }

        override fun deleteCheckpoint(checkpointId: String) {
            writableDatabase.delete("checkpoints", "checkpointId = ?", arrayOf(checkpointId))
            writableDatabase.delete("checkpoint_checkins", "checkpointId = ?", arrayOf(checkpointId))
        }

        override fun deleteCheckpointsForTrek(trekId: String) {
            writableDatabase.delete("checkpoints", "trekId = ?", arrayOf(trekId))
            writableDatabase.delete("checkpoint_checkins", "trekId = ?", arrayOf(trekId))
        }

        override fun deleteAllCheckpoints() {
            writableDatabase.delete("checkpoints", null, null)
            writableDatabase.delete("checkpoint_checkins", null, null)
        }

        override fun migrateCheckpointsToTrek(oldTrekId: String, newTrekId: String) {
            val values = ContentValues().apply { put("trekId", newTrekId) }
            writableDatabase.update("checkpoints", values, "trekId = ?", arrayOf(oldTrekId))
            writableDatabase.update("checkpoint_checkins", values, "trekId = ?", arrayOf(oldTrekId))
        }

        override fun insertCheckIn(checkIn: CheckpointCheckInEntity): Boolean {
            val values = ContentValues().apply {
                put("checkpointId", checkIn.checkpointId)
                put("trekId", checkIn.trekId)
                put("hikerId", checkIn.hikerId)
                put("hikerName", checkIn.hikerName)
                put("checkedInAt", checkIn.checkedInAt)
            }
            val id = writableDatabase.insertWithOnConflict(
                "checkpoint_checkins", null, values, SQLiteDatabase.CONFLICT_IGNORE
            )
            return id != -1L
        }

        override fun getCheckInsForCheckpoint(checkpointId: String): List<CheckpointCheckInEntity> {
            val list = mutableListOf<CheckpointCheckInEntity>()
            val cursor = readableDatabase.query(
                "checkpoint_checkins", null, "checkpointId = ?", arrayOf(checkpointId),
                null, null, "checkedInAt ASC"
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToCheckIn(it))
                }
            }
            return list
        }

        override fun getCheckInsForTrek(trekId: String): List<CheckpointCheckInEntity> {
            val list = mutableListOf<CheckpointCheckInEntity>()
            val cursor = readableDatabase.query(
                "checkpoint_checkins", null, "trekId = ?", arrayOf(trekId),
                null, null, "checkedInAt ASC"
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToCheckIn(it))
                }
            }
            return list
        }

        override fun hasHikerCheckedIn(checkpointId: String, hikerId: String): Boolean {
            val cursor = readableDatabase.query(
                "checkpoint_checkins", arrayOf("checkedInAt"),
                "checkpointId = ? AND hikerId = ?", arrayOf(checkpointId, hikerId),
                null, null, null
            )
            return cursor.use { it.count > 0 }
        }

        private fun cursorToCheckpoint(c: Cursor) = CheckpointEntity(
            checkpointId = c.getString(c.getColumnIndexOrThrow("checkpointId")),
            trekId = c.getString(c.getColumnIndexOrThrow("trekId")),
            sequenceNumber = c.getInt(c.getColumnIndexOrThrow("sequenceNumber")),
            name = c.getString(c.getColumnIndexOrThrow("name")),
            latitude = c.getDouble(c.getColumnIndexOrThrow("latitude")),
            longitude = c.getDouble(c.getColumnIndexOrThrow("longitude")),
            altitude = c.getDouble(c.getColumnIndexOrThrow("altitude")),
            radiusMeters = c.getFloat(c.getColumnIndexOrThrow("radiusMeters")),
            creatorId = c.getString(c.getColumnIndexOrThrow("creatorId")),
            creatorName = c.getString(c.getColumnIndexOrThrow("creatorName")),
            createdAt = c.getLong(c.getColumnIndexOrThrow("createdAt"))
        )

        private fun cursorToCheckIn(c: Cursor) = CheckpointCheckInEntity(
            checkpointId = c.getString(c.getColumnIndexOrThrow("checkpointId")),
            trekId = c.getString(c.getColumnIndexOrThrow("trekId")),
            hikerId = c.getString(c.getColumnIndexOrThrow("hikerId")),
            hikerName = c.getString(c.getColumnIndexOrThrow("hikerName")),
            checkedInAt = c.getLong(c.getColumnIndexOrThrow("checkedInAt"))
        )
    }
}
