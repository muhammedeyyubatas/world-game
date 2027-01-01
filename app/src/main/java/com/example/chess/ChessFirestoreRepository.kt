package com.example.chess

import android.content.Context
import com.example.R
import com.example.data.ChessRoomDoc
import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.engine.BoardTheme
import com.example.engine.RoomStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ChessFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Bulut modu için önce Google ile giriş yapmalısın.")
    }

    fun currentUidOrNull(): String? = auth.currentUser?.uid?.takeIf { it.isNotBlank() }

    suspend fun createRoom(
        roomCode: String,
        hostName: String,
        timeControl: ChessTimeControl,
        theme: BoardTheme
    ): Result<String> {
        val cleanCode = roomCode.uppercase().filter { it.isLetterOrDigit() }.take(10)
        val path = "chess_rooms/$cleanCode"
        return try {
            val uid = requireUserId()
            require(cleanCode.length >= 4) { "Oda kodu en az 4 karakter olmalı." }
            val safeName = hostName.trim().take(24).ifBlank { "Oyuncu 1" }
            val initialTime = timeControl.millis
            val payload = mapOf(
                "roomCode" to cleanCode,
                "status" to RoomStatus.WAITING.name,
                "timeControlSeconds" to timeControl.seconds.toLong(),
                "theme" to theme.name,
                "hostId" to uid,
                "hostName" to safeName,
                "hostReady" to false,
                "guestId" to "",
                "guestName" to "",
                "guestReady" to false,
                "hostIsWhite" to true,
                "board" to ChessEngine.INITIAL_BOARD,
                "currentTurn" to "W",
                "castling" to "KQkq",
                "enPassant" to "",
                "halfMoveClock" to 0L,
                "whiteTimeLeftMs" to initialTime,
                "blackTimeLeftMs" to initialTime,
                "turnStartedAtMs" to 0L,
                "lastMoveFrom" to "",
                "lastMoveTo" to "",
                "moveCount" to 0L,
                "winner" to 0L,
                "winReason" to "",
                "rematchHostRequested" to false,
                "rematchGuestRequested" to false,
                "spectatorCount" to 0L,
                "lastReactionEmoji" to "",
                "lastReactionSender" to "",
                "lastReactionId" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("chess_rooms").document(cleanCode).set(payload).await()
            Result.success(cleanCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinOrSpectateRoom(roomCode: String, playerName: String): Result<ChessRoomDoc> {
        val cleanCode = roomCode.trim().uppercase().filter { it.isLetterOrDigit() }
        val path = "chess_rooms/$cleanCode"
        return try {
            val uid = requireUserId()
            require(cleanCode.length in 4..12) { "Geçersiz oda kodu." }
            val docRef = db.collection("chess_rooms").document(cleanCode)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalArgumentException("Bu koda sahip bir satranç odası bulunamadı."))
            }
            val room = snap.toObject(
                ChessRoomDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Oda verisi okunamadı."))

            val safeName = playerName.trim().take(24).ifBlank { "Oyuncu 2" }
            if (room.status == RoomStatus.WAITING.name && room.guestId.isBlank() && room.hostId != uid) {
                docRef.update(
                    mapOf(
                        "guestId" to uid,
                        "guestName" to safeName,
                        "guestReady" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(room.copy(guestId = uid, guestName = safeName, guestReady = false))
            } else if (room.hostId != uid && room.guestId != uid) {
                docRef.update(
                    mapOf(
                        "spectatorCount" to (room.spectatorCount + 1L).coerceAtMost(500L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(room.copy(spectatorCount = room.spectatorCount + 1L))
            } else {
                Result.success(room)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeRoom(roomCode: String): Flow<ChessRoomDoc?> = flow {
        val uid = requireUserId()
        val path = "chess_rooms/$roomCode"
        emitAll(
            db.collection("chess_rooms").document(roomCode)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        ChessRoomDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun toggleReady(room: ChessGameState): Result<Unit> {
        val path = "chess_rooms/${room.roomCode}"
        return try {
            val uid = requireUserId()
            val isHost = uid == room.hostId
            val isGuest = room.guestId.isNotBlank() && uid == room.guestId
            if (!isHost && !isGuest) return Result.success(Unit)

            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val nowMs = System.currentTimeMillis()
            if (isHost) {
                val nextReady = !room.hostReady
                updates["hostReady"] = nextReady
                if (nextReady && room.guestReady && room.guestId.isNotBlank()) {
                    updates["status"] = RoomStatus.PLAYING.name
                    updates["turnStartedAtMs"] = nowMs
                }
            } else {
                val nextReady = !room.guestReady
                updates["guestReady"] = nextReady
                if (nextReady && room.hostReady) {
                    updates["status"] = RoomStatus.PLAYING.name
                    updates["turnStartedAtMs"] = nowMs
                }
            }
            db.collection("chess_rooms").document(room.roomCode).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun pushGameplayState(nextState: ChessGameState): Result<Unit> {
        val path = "chess_rooms/${nextState.roomCode}"
        return try {
            requireUserId()
            val updates = mapOf(
                "board" to nextState.board,
                "currentTurn" to nextState.currentTurn.code,
                "castling" to nextState.castling,
                "enPassant" to nextState.enPassant,
                "halfMoveClock" to nextState.halfMoveClock.toLong(),
                "whiteTimeLeftMs" to nextState.whiteTimeLeftMs,
                "blackTimeLeftMs" to nextState.blackTimeLeftMs,
                "turnStartedAtMs" to nextState.turnStartedAtMs,
                "lastMoveFrom" to nextState.lastMoveFrom,
                "lastMoveTo" to nextState.lastMoveTo,
                "moveCount" to nextState.moveCount.toLong(),
                "status" to nextState.status.name,
                "winner" to nextState.winner.toLong(),
                "winReason" to if (nextState.winReason == ChessWinReason.NONE) "" else nextState.winReason.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("chess_rooms").document(nextState.roomCode).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRoomTheme(roomCode: String, theme: BoardTheme): Result<Unit> {
        val path = "chess_rooms/$roomCode"
        return try {
            requireUserId()
            db.collection("chess_rooms").document(roomCode).update(
                mapOf(
                    "theme" to theme.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendReaction(room: ChessGameState, emoji: String, senderName: String): Result<Unit> {
        val path = "chess_rooms/${room.roomCode}"
        return try {
            requireUserId()
            val nextId = (room.lastReaction?.id ?: 0L) + 1L
            db.collection("chess_rooms").document(room.roomCode).update(
                mapOf(
                    "lastReactionEmoji" to emoji.take(16),
                    "lastReactionSender" to senderName.trim().take(24).ifBlank { "İzleyici" },
                    "lastReactionId" to nextId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun requestOrAcceptRematch(room: ChessGameState): Result<Unit> {
        val path = "chess_rooms/${room.roomCode}"
        return try {
            val uid = requireUserId()
            val isHost = uid == room.hostId
            val isGuest = room.guestId.isNotBlank() && uid == room.guestId
            if (!isHost && !isGuest) return Result.success(Unit)

            val opponentRequested = if (isHost) room.rematchGuestRequested else room.rematchHostRequested
            if (opponentRequested) {
                val initialTime = room.timeControl.millis
                db.collection("chess_rooms").document(room.roomCode).update(
                    mapOf(
                        "status" to RoomStatus.PLAYING.name,
                        "hostIsWhite" to !room.hostIsWhite,
                        "board" to ChessEngine.INITIAL_BOARD,
                        "currentTurn" to "W",
                        "castling" to "KQkq",
                        "enPassant" to "",
                        "halfMoveClock" to 0L,
                        "whiteTimeLeftMs" to initialTime,
                        "blackTimeLeftMs" to initialTime,
                        "turnStartedAtMs" to System.currentTimeMillis(),
                        "lastMoveFrom" to "",
                        "lastMoveTo" to "",
                        "moveCount" to 0L,
                        "winner" to 0L,
                        "winReason" to "",
                        "rematchHostRequested" to false,
                        "rematchGuestRequested" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val key = if (isHost) "rematchHostRequested" else "rematchGuestRequested"
                db.collection("chess_rooms").document(room.roomCode).update(
                    mapOf(
                        key to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun decrementSpectator(roomCode: String, currentCount: Int): Result<Unit> {
        val path = "chess_rooms/$roomCode"
        return try {
            requireUserId()
            db.collection("chess_rooms").document(roomCode).update(
                mapOf(
                    "spectatorCount" to (currentCount - 1).coerceAtLeast(0).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
