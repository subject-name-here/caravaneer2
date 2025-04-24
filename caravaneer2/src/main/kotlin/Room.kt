@file:OptIn(ExperimentalAtomicApi::class)

package com.unicorns.invisible

import io.ktor.server.application.Application
import io.ktor.server.routing.routing
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.delay
import java.util.Collections
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.random.Random


data class Room(
    val roomId: Int,
    val creator: DefaultWebSocketServerSession,
    var joiner: DefaultWebSocketServerSession? = null
) {
    val creatorNotification = AtomicReference<Boolean?>(null)
}
val rooms = mutableListOf<Room>()
val queue = Collections.synchronizedList(mutableListOf<DefaultWebSocketServerSession>())


suspend fun DefaultWebSocketServerSession.playGame(room: Room, otherPlayer: DefaultWebSocketServerSession) {
    for (frame in incoming) {
        if (frame is Frame.Text) {
            val text = frame.readText()
            otherPlayer.outgoing.send(frame)
            if (text.contains("OVER")) {
                rooms.remove(room)
                close(CloseReason(CloseReason.Codes.NORMAL, "Game Over."))
                return
            }
        }
    }
}


fun Application.configureRoomService() {
    routing {
        // Create city
        webSocket("/game/room/create/{roomId}") {
            val roomId = call.parameters["roomId"]?.toIntOrNull()
            if (roomId == null) {
                close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "bad room id."))
                return@webSocket
            }

            if (roomId !in rooms.map { it.roomId }) {
                val room = Room(roomId, this)
                rooms.add(room)

                repeat(38) {
                    if (room.creatorNotification.load() != null) {
                        return@repeat
                    }
                    delay(1000L)
                }

                if (room.creatorNotification.load() != true) {
                    rooms.remove(room)
                    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "but nobody came."))
                    return@webSocket
                }

                playGame(room, room.joiner!!)
            } else {
                close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "id already exists."))
            }
        }

        webSocket("/game/room/join") {
            val roomId = call.parameters["roomId"]?.toIntOrNull() ?: return@webSocket close(
                CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "bad room id.")
            )

            val room = rooms.find { it.roomId == roomId }
            if (room != null) {
                if (room.joiner == null) {
                    room.joiner = this
                    room.creatorNotification.store(true)

                    playGame(room, room.creator)
                } else {
                    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "room is busy already."))
                }
            } else {
                close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "id doesn't exist."))
            }
        }

        webSocket("/game/room/queue") {
            val room = if (queue.isEmpty()) {
                queue.add(this)
                try {
                    incoming.receive()
                } catch (_: Exception) {
                    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "but nobody came."))
                    return@webSocket
                }

                rooms.find { it.joiner == outgoing || it.creator == outgoing }
            } else {
                val otherPlayer = queue.first()
                val roomId = rooms.maxOfOrNull { it.roomId }?.plus(1) ?: 10
                if (Random.nextBoolean()) {
                    Room(roomId, otherPlayer, this)
                } else {
                    Room(roomId, this, otherPlayer)
                }.also { rooms.add(it) }
            }

            if (room == null) {
                return@webSocket close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "room glitch..."))
            }

            val otherPlayer = if (outgoing == room.creator) {
                room.joiner!!
            } else {
                room.creator
            }
            playGame(room, otherPlayer)
        }
    }
}