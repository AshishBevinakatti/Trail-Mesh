package com.example.mini_project.data.database

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.DatabaseErrorHandler
import android.database.DefaultDatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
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
import com.example.mini_project.domain.model.Message
import java.io.File
import java.util.Locale

class TrailMeshDatabase private constructor(context: Context) :
    SQLiteOpenHelper(
        context,
        DATABASE_NAME,
        null,
        DATABASE_VERSION,
        DatabaseErrorHandler { dbObj ->
            Log.e(TAG, "Database corruption detected on ${dbObj?.path}")
            try {
                DefaultDatabaseErrorHandler().onCorruption(dbObj)
            } catch (e: Exception) {
                Log.e(TAG, "Error in default corruption handler: ${e.message}", e)
            }
        }
    ) {

    companion object {
        const val DATABASE_NAME = "trailmesh.db"
        const val DATABASE_VERSION = 4
        private const val TAG = "TrailMeshDatabase"

        @Volatile
        private var INSTANCE: TrailMeshDatabase? = null

        fun getInstance(context: Context): TrailMeshDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: createInstance(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun createInstance(appContext: Context): TrailMeshDatabase {
            return try {
                val db = TrailMeshDatabase(appContext)
                // Proactively test writability to detect corruption/open errors early
                db.writableDatabase
                db
            } catch (e: Throwable) {
                Log.e(TAG, "Database initialization failed or corrupted, recovering clean database: ${e.message}", e)
                recoverCleanDatabase(appContext)
            }
        }

        fun recoverCleanDatabase(appContext: Context): TrailMeshDatabase {
            synchronized(this) {
                try {
                    INSTANCE?.close()
                } catch (e: Exception) {
                    Log.w(TAG, "Error closing corrupted database: ${e.message}")
                }
                INSTANCE = null

                try {
                    appContext.deleteDatabase(DATABASE_NAME)
                    val dbFile = appContext.getDatabasePath(DATABASE_NAME)
                    if (dbFile != null) {
                        File("${dbFile.path}-wal").delete()
                        File("${dbFile.path}-shm").delete()
                        File("${dbFile.path}-journal").delete()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error deleting corrupted database files: ${e.message}")
                }

                val fresh = TrailMeshDatabase(appContext)
                try {
                    fresh.writableDatabase
                } catch (e: Throwable) {
                    Log.e(TAG, "Failed to initialize clean database: ${e.message}", e)
                }
                INSTANCE = fresh
                return fresh
            }
        }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        try {
            db.enableWriteAheadLogging()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enable WAL: ${e.message}")
        }
        try {
            db.setForeignKeyConstraintsEnabled(true)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enable foreign keys: ${e.message}")
        }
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

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        Log.w(TAG, "Database downgrade from $oldVersion to $newVersion. Recreating tables safely.")
        dropAllTables(db)
        onCreate(db)
    }

    private fun dropAllTables(db: SQLiteDatabase) {
        val tables = listOf(
            "checkpoint_checkins", "checkpoints", "member_events",
            "sos_acknowledgements", "sos_incidents", "conversation_reads",
            "acknowledgements", "image_chunks", "image_transfers",
            "routes", "messages", "peers", "treks"
        )
        tables.forEach { table ->
            try {
                db.execSQL("DROP TABLE IF EXISTS $table;")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to drop table $table: ${e.message}")
            }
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

    private fun Cursor.getStringSafe(column: String, default: String = ""): String {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getString(idx) ?: default else default
    }

    private fun Cursor.getStringOrNullSafe(column: String): String? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getString(idx) else null
    }

    private fun Cursor.getLongSafe(column: String, default: Long = 0L): Long {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else default
    }

    private fun Cursor.getLongOrNullSafe(column: String): Long? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else null
    }

    private fun Cursor.getIntSafe(column: String, default: Int = 0): Int {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else default
    }

    private fun Cursor.getIntOrNullSafe(column: String): Int? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else null
    }

    private fun Cursor.getDoubleSafe(column: String, default: Double = 0.0): Double {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getDouble(idx) else default
    }

    private fun Cursor.getDoubleOrNullSafe(column: String): Double? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getDouble(idx) else null
    }

    private fun Cursor.getFloatOrNullSafe(column: String): Float? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getFloat(idx) else null
    }

    private fun Cursor.getBlobSafe(column: String): ByteArray {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getBlob(idx) ?: ByteArray(0) else ByteArray(0)
    }

    fun <T> withTransaction(block: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        return try {
            val result = block(db)
            db.setTransactionSuccessful()
            result
        } finally {
            try {
                db.endTransaction()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to end database transaction: ${e.message}", e)
            }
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
            return try {
                val cursor = readableDatabase.query("treks", null, "trekId = ?", arrayOf(trekId), null, null, null)
                cursor.use { if (it.moveToFirst()) cursorToTrek(it) else null }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get trek $trekId: ${e.message}", e)
                null
            }
        }

        override fun getAllTreks(): List<TrekEntity> {
            val list = mutableListOf<TrekEntity>()
            try {
                val cursor = readableDatabase.query("treks", null, null, null, null, null, "createdAt DESC")
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToTrek(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted trek row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to query all treks: ${e.message}", e)
            }
            return list
        }

        override fun deleteTrek(trekId: String) {
            try {
                writableDatabase.delete("treks", "trekId = ?", arrayOf(trekId))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete trek $trekId: ${e.message}", e)
            }
        }

        private fun cursorToTrek(c: Cursor) = TrekEntity(
            trekId = c.getStringSafe("trekId"),
            trekName = c.getStringSafe("trekName", "Unnamed Trek"),
            creatorId = c.getStringSafe("creatorId"),
            createdAt = c.getLongSafe("createdAt", System.currentTimeMillis()),
            status = c.getStringSafe("status", "ACTIVE"),
            passkey = c.getStringOrNullSafe("passkey"),
            description = c.getStringSafe("description"),
            privacyMode = c.getStringSafe("privacyMode", "INVITE_ONLY"),
            ownerId = c.getStringSafe("ownerId"),
            archived = c.getIntSafe("archived", 0) == 1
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
            return try {
                val cursor = readableDatabase.query("peers", null, "peerId = ?", arrayOf(peerId), null, null, null)
                cursor.use { if (it.moveToFirst()) cursorToPeer(it) else null }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get peer $peerId: ${e.message}", e)
                null
            }
        }

        override fun getAllPeers(): List<PeerEntity> {
            val list = mutableListOf<PeerEntity>()
            try {
                val cursor = readableDatabase.query("peers", null, null, null, null, null, "lastSeen DESC")
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToPeer(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted peer row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to query all peers: ${e.message}", e)
            }
            return list
        }

        override fun getPeersByTrek(trekId: String): List<PeerEntity> {
            val list = mutableListOf<PeerEntity>()
            try {
                val cursor = readableDatabase.query("peers", null, "trekId = ?", arrayOf(trekId), null, null, "lastSeen DESC")
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToPeer(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted peer row for trek: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to query peers for trek $trekId: ${e.message}", e)
            }
            return list
        }

        override fun updateConnectionState(peerId: String, state: String) {
            try {
                val values = ContentValues().apply { put("connectionState", state) }
                writableDatabase.update("peers", values, "peerId = ?", arrayOf(peerId))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update connection state for $peerId: ${e.message}", e)
            }
        }

        override fun updateLastSeen(peerId: String, lastSeen: Long, rssi: Int) {
            try {
                val values = ContentValues().apply {
                    put("lastSeen", lastSeen)
                    put("rssi", rssi)
                }
                writableDatabase.update("peers", values, "peerId = ?", arrayOf(peerId))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update last seen for $peerId: ${e.message}", e)
            }
        }

        override fun deletePeer(peerId: String) {
            try {
                writableDatabase.delete("peers", "peerId = ?", arrayOf(peerId))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete peer $peerId: ${e.message}", e)
            }
        }

        override fun deleteAllPeers() {
            try {
                writableDatabase.delete("peers", null, null)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete all peers: ${e.message}", e)
            }
        }

        private fun cursorToPeer(c: Cursor) = PeerEntity(
            peerId = c.getStringSafe("peerId"),
            displayName = c.getStringSafe("displayName", "Trekker"),
            trekId = c.getStringOrNullSafe("trekId"),
            connectionState = c.getStringSafe("connectionState", "DISCONNECTED"),
            lastSeen = c.getLongSafe("lastSeen", System.currentTimeMillis()),
            rssi = c.getIntSafe("rssi", -100),
            batteryLevel = c.getIntOrNullSafe("batteryLevel"),
            bluetoothAddress = c.getStringOrNullSafe("bluetoothAddress")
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
            return try {
                val cursor = readableDatabase.query("messages", null, "messageId = ?", arrayOf(messageId), null, null, null)
                cursor.use { if (it.moveToFirst()) cursorToMessage(it) else null }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get message $messageId: ${e.message}", e)
                null
            }
        }

        override fun getAllMessages(): List<MessageEntity> {
            val list = mutableListOf<MessageEntity>()
            try {
                val cursor = readableDatabase.query("messages", null, null, null, null, null, "createdAt ASC")
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToMessage(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted message row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to query all messages: ${e.message}", e)
            }
            return list
        }

        override fun getMessagesForConversation(peerId: String, localNodeId: String): List<MessageEntity> {
            val list = mutableListOf<MessageEntity>()
            try {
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
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToMessage(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted conversation message row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get messages for conversation with $peerId: ${e.message}", e)
            }
            return list
        }

        override fun getMessagesForTrekConversation(
            trekId: String,
            peerId: String,
            localNodeId: String
        ): List<MessageEntity> {
            val list = mutableListOf<MessageEntity>()
            try {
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
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToMessage(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted trek message row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get trek messages: ${e.message}", e)
            }
            return list
        }

        override fun getQueuedMessages(): List<MessageEntity> {
            val list = mutableListOf<MessageEntity>()
            try {
                val cursor = readableDatabase.query("messages", null, "status = 'QUEUED'", null, null, null, "priority DESC, createdAt ASC")
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToMessage(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted queued message row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get queued messages: ${e.message}", e)
            }
            return list
        }

        override fun getPendingRetryMessages(maxRetries: Int): List<MessageEntity> {
            val list = mutableListOf<MessageEntity>()
            try {
                val cursor = readableDatabase.query(
                    "messages",
                    null,
                    "(status = 'QUEUED' OR status = 'RETRYING' OR status = 'SENDING' OR status = 'FORWARDED') AND retryCount <= ?",
                    arrayOf(maxRetries.toString()),
                    null,
                    null,
                    "priority DESC, createdAt ASC"
                )
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToMessage(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted retry message row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get pending retry messages: ${e.message}", e)
            }
            return list
        }

        override fun updateMessageStatus(messageId: String, status: String, retryIncrement: Boolean) {
            try {
                val guard = "WHERE messageId = ? AND (" +
                    "status NOT IN ('DELIVERED','FAILED') OR ? = 'DELIVERED' OR " +
                    "(status = 'FAILED' AND ? = 'FAILED'))"
                val sql = if (retryIncrement) {
                    "UPDATE messages SET status = ?, retryCount = retryCount + 1 $guard"
                } else {
                    "UPDATE messages SET status = ? $guard"
                }
                writableDatabase.execSQL(sql, arrayOf(status, messageId, status, status))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update message status for $messageId: ${e.message}", e)
            }
        }

        override fun resetMessageForRetry(messageId: String) {
            try {
                writableDatabase.execSQL(
                    "UPDATE messages SET status = 'QUEUED', retryCount = 0 WHERE messageId = ?",
                    arrayOf(messageId)
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to reset message for retry $messageId: ${e.message}", e)
            }
        }

        override fun deleteMessage(messageId: String) {
            try {
                writableDatabase.delete("messages", "messageId = ?", arrayOf(messageId))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete message $messageId: ${e.message}", e)
            }
        }

        private fun cursorToMessage(c: Cursor) = MessageEntity(
            messageId = c.getStringSafe("messageId"),
            senderId = c.getStringSafe("senderId"),
            senderName = c.getStringSafe("senderName", "Trekker"),
            destinationId = c.getStringSafe("destinationId", Message.BROADCAST_DESTINATION),
            trekId = c.getStringSafe("trekId", "DEFAULT_TREK"),
            type = c.getStringSafe("type", "TEXT"),
            payload = c.getStringSafe("payload"),
            priority = c.getIntSafe("priority", 1),
            ttl = c.getIntSafe("ttl", 7),
            createdAt = c.getLongSafe("createdAt", System.currentTimeMillis()),
            status = c.getStringSafe("status", "QUEUED"),
            retryCount = c.getIntSafe("retryCount", 0),
            hopCount = c.getIntSafe("hopCount", 0),
            isOutgoing = c.getIntSafe("isOutgoing", 0) == 1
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
            try {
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
                        val key = if (!it.isNull(0)) it.getString(0) else null
                        if (!key.isNullOrBlank()) {
                            reads[key] = it.getLong(1)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to query all reads: ${e.message}", e)
            }
            return reads
        }

        override fun markRead(conversationId: String, timestamp: Long) {
            try {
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
            } catch (e: Exception) {
                Log.e(TAG, "Failed to mark conversation read for $conversationId: ${e.message}", e)
            }
        }

        private fun normalizeConversationId(id: String): String =
            id.trim().uppercase(Locale.ROOT)
    }

    val routeDao: RouteDao = object : RouteDao {
        override fun insertOrUpdate(route: RouteEntity) {
            try {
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
            } catch (e: Exception) {
                Log.e(TAG, "Failed to insert or update route ${route.source}->${route.destination}: ${e.message}", e)
            }
        }

        override fun getRoute(source: String, destination: String): RouteEntity? {
            return try {
                val cursor = readableDatabase.query(
                    "routes",
                    null,
                    "source = ? AND destination = ? AND isValid = 1",
                    arrayOf(source, destination),
                    null,
                    null,
                    null
                )
                cursor.use { if (it.moveToFirst()) cursorToRoute(it) else null }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get route $source->$destination: ${e.message}", e)
                null
            }
        }

        override fun getAllValidRoutes(currentTime: Long): List<RouteEntity> {
            val list = mutableListOf<RouteEntity>()
            try {
                val cursor = readableDatabase.query(
                    "routes",
                    null,
                    "isValid = 1 AND expiresAt > ?",
                    arrayOf(currentTime.toString()),
                    null,
                    null,
                    "hopCount ASC"
                )
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToRoute(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted route row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to query valid routes: ${e.message}", e)
            }
            return list
        }

        override fun invalidateRoute(source: String, destination: String) {
            try {
                val values = ContentValues().apply { put("isValid", 0) }
                writableDatabase.update("routes", values, "source = ? AND destination = ?", arrayOf(source, destination))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to invalidate route $source->$destination: ${e.message}", e)
            }
        }

        override fun invalidateAllRoutesThroughNode(nodeId: String) {
            val safeNode = nodeId.trim()
            if (safeNode.isBlank()) return
            try {
                // Atomic SQL update prevents cursor-holding lock collision with writers
                writableDatabase.execSQL(
                    """
                    UPDATE routes SET isValid = 0 
                    WHERE isValid = 1 AND (
                        pathJson = ? OR 
                        pathJson LIKE ? OR 
                        pathJson LIKE ? OR 
                        pathJson LIKE ?
                    )
                    """.trimIndent(),
                    arrayOf(safeNode, "$safeNode,%", "%,$safeNode", "%,$safeNode,%")
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to invalidate routes through node $nodeId: ${e.message}", e)
            }
        }

        override fun deleteExpiredRoutes(currentTime: Long) {
            try {
                writableDatabase.delete("routes", "expiresAt <= ?", arrayOf(currentTime.toString()))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete expired routes: ${e.message}", e)
            }
        }

        private fun cursorToRoute(c: Cursor) = RouteEntity(
            id = c.getLongSafe("id", 0L),
            source = c.getStringSafe("source"),
            destination = c.getStringSafe("destination"),
            pathJson = c.getStringSafe("pathJson"),
            hopCount = c.getIntSafe("hopCount", 1),
            createdAt = c.getLongSafe("createdAt", System.currentTimeMillis()),
            expiresAt = c.getLongSafe("expiresAt", System.currentTimeMillis() + 60_000L),
            isValid = c.getIntSafe("isValid", 1) == 1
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
            try {
                val values = ContentValues().apply {
                    put("status", status)
                    put("receivedChunks", receivedChunks)
                }
                writableDatabase.update("image_transfers", values, "transferId = ?", arrayOf(transferId))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update transfer status for $transferId: ${e.message}", e)
            }
        }

        override fun getTransferById(transferId: String): ImageTransferEntity? {
            return try {
                val cursor = readableDatabase.query("image_transfers", null, "transferId = ?", arrayOf(transferId), null, null, null)
                cursor.use { if (it.moveToFirst()) cursorToTransfer(it) else null }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get transfer $transferId: ${e.message}", e)
                null
            }
        }

        override fun getAllTransfers(): List<ImageTransferEntity> {
            val list = mutableListOf<ImageTransferEntity>()
            try {
                val cursor = readableDatabase.query("image_transfers", null, null, null, null, null, "createdAt DESC")
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToTransfer(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted image transfer row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to query image transfers: ${e.message}", e)
            }
            return list
        }

        override fun insertChunk(chunk: ImageChunkEntity) {
            try {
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
            } catch (e: Exception) {
                Log.e(TAG, "Failed to insert chunk ${chunk.chunkId}: ${e.message}", e)
            }
        }

        override fun getChunksForTransfer(transferId: String): List<ImageChunkEntity> {
            val list = mutableListOf<ImageChunkEntity>()
            try {
                val cursor = readableDatabase.query("image_chunks", null, "transferId = ?", arrayOf(transferId), null, null, "sequenceNumber ASC")
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToChunk(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted chunk row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get chunks for transfer $transferId: ${e.message}", e)
            }
            return list
        }

        override fun getReceivedChunkIndices(transferId: String): List<Int> {
            val list = mutableListOf<Int>()
            try {
                val cursor = readableDatabase.query("image_chunks", arrayOf("sequenceNumber"), "transferId = ?", arrayOf(transferId), null, null, "sequenceNumber ASC")
                cursor.use { while (it.moveToNext()) list.add(it.getInt(0)) }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get received chunk indices for $transferId: ${e.message}", e)
            }
            return list
        }

        override fun deleteChunks(transferId: String) {
            try {
                writableDatabase.delete("image_chunks", "transferId = ?", arrayOf(transferId))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete chunks for $transferId: ${e.message}", e)
            }
        }

        private fun cursorToTransfer(c: Cursor) = ImageTransferEntity(
            transferId = c.getStringSafe("transferId"),
            messageId = c.getStringSafe("messageId"),
            senderId = c.getStringSafe("senderId"),
            receiverId = c.getStringSafe("receiverId"),
            trekId = c.getStringSafe("trekId", "DEFAULT_TREK"),
            totalChunks = c.getIntSafe("totalChunks", 0),
            receivedChunks = c.getIntSafe("receivedChunks", 0),
            checksum = c.getStringSafe("checksum"),
            status = c.getStringSafe("status", "INITIATED"),
            filePath = c.getStringOrNullSafe("filePath"),
            mimeType = c.getStringSafe("mimeType", "image/jpeg"),
            totalBytes = c.getLongSafe("totalBytes", 0L),
            createdAt = c.getLongSafe("createdAt", System.currentTimeMillis())
        )

        private fun cursorToChunk(c: Cursor) = ImageChunkEntity(
            chunkId = c.getStringSafe("chunkId"),
            transferId = c.getStringSafe("transferId"),
            sequenceNumber = c.getIntSafe("sequenceNumber", 0),
            totalChunks = c.getIntSafe("totalChunks", 0),
            payload = c.getBlobSafe("payload"),
            checksum = c.getLongSafe("checksum", 0L),
            status = c.getStringSafe("status", "PENDING")
        )
    }

    val acknowledgementDao: AcknowledgementDao = object : AcknowledgementDao {
        override fun insert(ack: AcknowledgementEntity) {
            try {
                val values = ContentValues().apply {
                    put("messageId", ack.messageId)
                    put("senderId", ack.senderId)
                    put("receiverId", ack.receiverId)
                    put("isEndToEnd", if (ack.isEndToEnd) 1 else 0)
                    put("status", ack.status)
                    put("timestamp", ack.timestamp)
                }
                writableDatabase.insert("acknowledgements", null, values)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to insert acknowledgement: ${e.message}", e)
            }
        }

        override fun getAcksForMessage(messageId: String): List<AcknowledgementEntity> {
            val list = mutableListOf<AcknowledgementEntity>()
            try {
                val cursor = readableDatabase.query("acknowledgements", null, "messageId = ?", arrayOf(messageId), null, null, "timestamp ASC")
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(
                                AcknowledgementEntity(
                                    id = it.getLongSafe("id", 0L),
                                    messageId = it.getStringSafe("messageId"),
                                    senderId = it.getStringSafe("senderId"),
                                    receiverId = it.getStringSafe("receiverId"),
                                    isEndToEnd = it.getIntSafe("isEndToEnd", 0) == 1,
                                    status = it.getStringSafe("status"),
                                    timestamp = it.getLongSafe("timestamp", System.currentTimeMillis())
                                )
                            )
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted ack row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get acks for message $messageId: ${e.message}", e)
            }
            return list
        }
    }

    val sosIncidentDao: SosIncidentDao = object : SosIncidentDao {
        override fun insertOrUpdate(incident: SosIncidentEntity) {
            try {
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
            } catch (e: Exception) {
                Log.e(TAG, "Failed to insert or update SOS incident ${incident.sosId}: ${e.message}", e)
            }
        }

        override fun getIncident(sosId: String): SosIncidentEntity? {
            return try {
                val cursor = readableDatabase.query(
                    "sos_incidents", null, "sosId = ?", arrayOf(sosId), null, null, null
                )
                cursor.use { if (it.moveToFirst()) cursorToSos(it) else null }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get SOS incident $sosId: ${e.message}", e)
                null
            }
        }

        override fun getAllIncidents(): List<SosIncidentEntity> =
            querySos(null, null)

        override fun getOpenIncidents(): List<SosIncidentEntity> =
            querySos("status IN ('ACTIVE','ESCALATED')", null)

        override fun getIncidentsForTrek(trekId: String): List<SosIncidentEntity> =
            querySos("trekId = ?", arrayOf(trekId))

        private fun querySos(selection: String?, args: Array<String>?): List<SosIncidentEntity> {
            val list = mutableListOf<SosIncidentEntity>()
            try {
                val cursor = readableDatabase.query(
                    "sos_incidents", null, selection, args, null, null, "createdAt DESC"
                )
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToSos(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted SOS row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to query SOS incidents: ${e.message}", e)
            }
            return list
        }

        override fun insertAck(ack: SosAckEntity): Boolean {
            return try {
                val values = ContentValues().apply {
                    put("sosId", ack.sosId)
                    put("responderId", ack.responderId)
                    put("responderName", ack.responderName)
                    put("type", ack.type)
                    put("message", ack.message)
                    put("timestamp", ack.timestamp)
                }
                writableDatabase.insertWithOnConflict(
                    "sos_acknowledgements", null, values, SQLiteDatabase.CONFLICT_IGNORE
                ) != -1L
            } catch (e: Exception) {
                Log.e(TAG, "Failed to insert SOS ack: ${e.message}", e)
                false
            }
        }

        override fun getAcks(sosId: String): List<SosAckEntity> {
            val list = mutableListOf<SosAckEntity>()
            try {
                val cursor = readableDatabase.query(
                    "sos_acknowledgements", null, "sosId = ?", arrayOf(sosId), null, null, "timestamp ASC"
                )
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToAck(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted SOS ack row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get acks for SOS $sosId: ${e.message}", e)
            }
            return list
        }

        override fun getExplicitAckCount(sosId: String): Int {
            return try {
                val cursor = readableDatabase.rawQuery(
                    "SELECT COUNT(DISTINCT responderId) FROM sos_acknowledgements WHERE sosId = ?",
                    arrayOf(sosId)
                )
                cursor.use { if (it.moveToFirst()) it.getInt(0) else 0 }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get explicit ack count for SOS $sosId: ${e.message}", e)
                0
            }
        }

        private fun cursorToSos(c: Cursor) = SosIncidentEntity(
            sosId = c.getStringSafe("sosId"),
            trekId = c.getStringSafe("trekId", "DEFAULT_TREK"),
            senderId = c.getStringSafe("senderId"),
            senderName = c.getStringSafe("senderName", "Hiker"),
            createdAt = c.getLongSafe("createdAt", System.currentTimeMillis()),
            latitude = c.getDoubleOrNullSafe("latitude"),
            longitude = c.getDoubleOrNullSafe("longitude"),
            locationAccuracyMeters = c.getFloatOrNullSafe("locationAccuracyMeters"),
            locationAgeMs = c.getLongOrNullSafe("locationAgeMs"),
            message = c.getStringSafe("message"),
            status = c.getStringSafe("status", "ACTIVE"),
            escalationDeadline = c.getLongSafe("escalationDeadline", System.currentTimeMillis() + 180_000L),
            updatedAt = c.getLongSafe("updatedAt", System.currentTimeMillis()),
            origin = c.getIntSafe("origin", 0) == 1,
            escalationBroadcastAt = c.getLongOrNullSafe("escalationBroadcastAt")
        )

        private fun cursorToAck(c: Cursor) = SosAckEntity(
            id = c.getLongSafe("id", 0L),
            sosId = c.getStringSafe("sosId"),
            responderId = c.getStringSafe("responderId"),
            responderName = c.getStringSafe("responderName", "Responder"),
            type = c.getStringSafe("type", "ACKNOWLEDGED"),
            message = c.getStringSafe("message"),
            timestamp = c.getLongSafe("timestamp", System.currentTimeMillis())
        )
    }

    val memberEventDao: MemberEventDao = object : MemberEventDao {
        override fun insert(event: MemberEventEntity): Boolean {
            return try {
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
                writableDatabase.insertWithOnConflict(
                    "member_events", null, values, SQLiteDatabase.CONFLICT_IGNORE
                ) != -1L
            } catch (e: Exception) {
                Log.e(TAG, "Failed to insert member event: ${e.message}", e)
                false
            }
        }

        override fun getEvent(eventId: String): MemberEventEntity? {
            return try {
                val cursor = readableDatabase.query(
                    "member_events", null, "eventId = ?", arrayOf(eventId), null, null, null
                )
                cursor.use { if (it.moveToFirst()) cursorToEvent(it) else null }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get event $eventId: ${e.message}", e)
                null
            }
        }

        override fun getAllEvents(): List<MemberEventEntity> = queryEvents(null, null)

        override fun getEventsForTrek(trekId: String): List<MemberEventEntity> =
            queryEvents("trekId = ?", arrayOf(trekId))

        override fun getOpenDisconnectEvent(trekId: String, actorId: String): MemberEventEntity? {
            return try {
                val cursor = readableDatabase.query(
                    "member_events", null,
                    "trekId = ? AND actorId = ? AND type = 'DISCONNECTED' AND resolved = 0",
                    arrayOf(trekId, actorId), null, null, "timestamp DESC"
                )
                cursor.use { if (it.moveToFirst()) cursorToEvent(it) else null }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get open disconnect event for $actorId: ${e.message}", e)
                null
            }
        }

        override fun resolveDisconnectEvents(trekId: String, actorId: String, timestamp: Long) {
            try {
                val values = ContentValues().apply { put("resolved", 1) }
                writableDatabase.update(
                    "member_events", values,
                    "trekId = ? AND actorId = ? AND type = 'DISCONNECTED' AND resolved = 0",
                    arrayOf(trekId, actorId)
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to resolve disconnect events for $actorId: ${e.message}", e)
            }
        }

        private fun queryEvents(selection: String?, args: Array<String>?): List<MemberEventEntity> {
            val list = mutableListOf<MemberEventEntity>()
            try {
                val cursor = readableDatabase.query(
                    "member_events", null, selection, args, null, null, "timestamp DESC"
                )
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToEvent(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted member event row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to query member events: ${e.message}", e)
            }
            return list
        }

        private fun cursorToEvent(c: Cursor) = MemberEventEntity(
            eventId = c.getStringSafe("eventId"),
            trekId = c.getStringSafe("trekId", "DEFAULT_TREK"),
            actorId = c.getStringSafe("actorId"),
            actorName = c.getStringSafe("actorName", "Hiker"),
            type = c.getStringSafe("type", "DISCONNECTED"),
            timestamp = c.getLongSafe("timestamp", System.currentTimeMillis()),
            lastSeen = c.getLongOrNullSafe("lastSeen"),
            latitude = c.getDoubleOrNullSafe("latitude"),
            longitude = c.getDoubleOrNullSafe("longitude"),
            resolved = c.getIntSafe("resolved", 0) == 1
        )
    }

    val checkpointDao: CheckpointDao = object : CheckpointDao {
        override fun insertOrUpdateCheckpoint(checkpoint: CheckpointEntity) {
            try {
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
            } catch (e: Exception) {
                Log.e(TAG, "Failed to insert or update checkpoint ${checkpoint.checkpointId}: ${e.message}", e)
            }
        }

        override fun getCheckpointsForTrek(trekId: String): List<CheckpointEntity> {
            val list = mutableListOf<CheckpointEntity>()
            try {
                val cursor = readableDatabase.query(
                    "checkpoints", null, "trekId = ?", arrayOf(trekId),
                    null, null, "sequenceNumber ASC"
                )
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToCheckpoint(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted checkpoint row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get checkpoints for trek $trekId: ${e.message}", e)
            }
            return list
        }

        override fun getCheckpointById(checkpointId: String): CheckpointEntity? {
            return try {
                val cursor = readableDatabase.query(
                    "checkpoints", null, "checkpointId = ?", arrayOf(checkpointId),
                    null, null, null
                )
                cursor.use { if (it.moveToFirst()) cursorToCheckpoint(it) else null }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get checkpoint $checkpointId: ${e.message}", e)
                null
            }
        }

        override fun deleteCheckpoint(checkpointId: String) {
            try {
                writableDatabase.delete("checkpoints", "checkpointId = ?", arrayOf(checkpointId))
                writableDatabase.delete("checkpoint_checkins", "checkpointId = ?", arrayOf(checkpointId))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete checkpoint $checkpointId: ${e.message}", e)
            }
        }

        override fun deleteCheckpointsForTrek(trekId: String) {
            try {
                writableDatabase.delete("checkpoints", "trekId = ?", arrayOf(trekId))
                writableDatabase.delete("checkpoint_checkins", "trekId = ?", arrayOf(trekId))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete checkpoints for trek $trekId: ${e.message}", e)
            }
        }

        override fun deleteAllCheckpoints() {
            try {
                writableDatabase.delete("checkpoints", null, null)
                writableDatabase.delete("checkpoint_checkins", null, null)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete all checkpoints: ${e.message}", e)
            }
        }

        override fun migrateCheckpointsToTrek(oldTrekId: String, newTrekId: String) {
            try {
                val values = ContentValues().apply { put("trekId", newTrekId) }
                writableDatabase.update("checkpoints", values, "trekId = ?", arrayOf(oldTrekId))
                writableDatabase.update("checkpoint_checkins", values, "trekId = ?", arrayOf(oldTrekId))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to migrate checkpoints from $oldTrekId to $newTrekId: ${e.message}", e)
            }
        }

        override fun insertCheckIn(checkIn: CheckpointCheckInEntity): Boolean {
            return try {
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
                id != -1L
            } catch (e: Exception) {
                Log.e(TAG, "Failed to insert checkin: ${e.message}", e)
                false
            }
        }

        override fun getCheckInsForCheckpoint(checkpointId: String): List<CheckpointCheckInEntity> {
            val list = mutableListOf<CheckpointCheckInEntity>()
            try {
                val cursor = readableDatabase.query(
                    "checkpoint_checkins", null, "checkpointId = ?", arrayOf(checkpointId),
                    null, null, "checkedInAt ASC"
                )
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToCheckIn(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted check-in row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get checkins for checkpoint $checkpointId: ${e.message}", e)
            }
            return list
        }

        override fun getCheckInsForTrek(trekId: String): List<CheckpointCheckInEntity> {
            val list = mutableListOf<CheckpointCheckInEntity>()
            try {
                val cursor = readableDatabase.query(
                    "checkpoint_checkins", null, "trekId = ?", arrayOf(trekId),
                    null, null, "checkedInAt ASC"
                )
                cursor.use {
                    while (it.moveToNext()) {
                        try {
                            list.add(cursorToCheckIn(it))
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping corrupted trek check-in row: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get checkins for trek $trekId: ${e.message}", e)
            }
            return list
        }

        override fun hasHikerCheckedIn(checkpointId: String, hikerId: String): Boolean {
            return try {
                val cursor = readableDatabase.query(
                    "checkpoint_checkins", arrayOf("checkedInAt"),
                    "checkpointId = ? AND hikerId = ?", arrayOf(checkpointId, hikerId),
                    null, null, null
                )
                cursor.use { it.count > 0 }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to verify check-in for $hikerId at $checkpointId: ${e.message}", e)
                false
            }
        }

        private fun cursorToCheckpoint(c: Cursor) = CheckpointEntity(
            checkpointId = c.getStringSafe("checkpointId"),
            trekId = c.getStringSafe("trekId", "DEFAULT_TREK"),
            sequenceNumber = c.getIntSafe("sequenceNumber", 0),
            name = c.getStringSafe("name", "Checkpoint"),
            latitude = c.getDoubleSafe("latitude", 0.0),
            longitude = c.getDoubleSafe("longitude", 0.0),
            altitude = c.getDoubleSafe("altitude", 0.0),
            radiusMeters = c.getFloatOrNullSafe("radiusMeters") ?: 20.0f,
            creatorId = c.getStringSafe("creatorId"),
            creatorName = c.getStringSafe("creatorName", "Leader"),
            createdAt = c.getLongSafe("createdAt", System.currentTimeMillis())
        )

        private fun cursorToCheckIn(c: Cursor) = CheckpointCheckInEntity(
            checkpointId = c.getStringSafe("checkpointId"),
            trekId = c.getStringSafe("trekId", "DEFAULT_TREK"),
            hikerId = c.getStringSafe("hikerId"),
            hikerName = c.getStringSafe("hikerName", "Hiker"),
            checkedInAt = c.getLongSafe("checkedInAt", System.currentTimeMillis())
        )
    }
}
