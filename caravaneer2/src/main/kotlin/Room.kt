package com.unicorns.invisible

import io.ktor.server.application.Application
import io.ktor.server.routing.routing
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.delay
import java.util.Collections
import kotlin.random.Random


data class Room(
    val roomId: Int,
    val isWild: Boolean,
    val isCustomDeck: Boolean,
    val creator: DefaultWebSocketServerSession,
    var joiner: DefaultWebSocketServerSession? = null
) {
    val creatorNotification = atomic<Boolean?>(null)
}
val rooms = Collections.synchronizedList(mutableListOf<Room>())

data class QueueMember(
    val session: DefaultWebSocketServerSession,
    val isWild: Boolean,
    val isCustomDeck: Boolean,
)
val queue = Collections.synchronizedList(mutableListOf<QueueMember>())


suspend fun DefaultWebSocketServerSession.playGame(room: Room, otherPlayer: DefaultWebSocketServerSession) {
    outgoing.send(Frame.Text("LET THE GAME BEGIN"))
    if (this == room.creator) {
        outgoing.send(Frame.Text("BEGIN THE END."))
    } else {
        outgoing.send(Frame.Text("WAIT."))
    }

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
        webSocket("/game/room/join/{roomId}/{ww}/{cd}") {
            val roomId = call.parameters["roomId"]?.toIntOrNull() ?: return@webSocket close(
                CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "bad room id.")
            )
            val ww = call.parameters["ww"]?.toBooleanStrictOrNull() ?: return@webSocket close(
                CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "bad parameter ww.")
            )
            val cd = call.parameters["cd"]?.toBooleanStrictOrNull() ?: return@webSocket close(
                CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "bad parameter cd.")
            )

            val room = rooms.find { it.roomId == roomId }
            if (room != null) {
                if (room.joiner == null) {
                    room.joiner = this
                    room.creatorNotification.getAndSet(true)

                    playGame(room, room.creator)
                } else {
                    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "room is busy already."))
                }
            } else {
                val room = Room(roomId, ww, cd, this)
                rooms.add(room)

                repeat(57) {
                    if (room.creatorNotification.value != null) {
                        return@repeat
                    }
                    delay(1000L)
                }

                if (room.creatorNotification.value != true) {
                    rooms.remove(room)
                    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "but nobody came."))
                    return@webSocket
                }

                playGame(room, room.joiner!!)
            }
        }

//        webSocket("/game/room/queue") {
//            val room = if (queue.isEmpty()) {
//                queue.add(this)
//                try {
//                    incoming.receive()
//                } catch (_: Exception) {
//                    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "but nobody came."))
//                    return@webSocket
//                }
//
//                rooms.find { it.joiner == outgoing || it.creator == outgoing }
//            } else {
//                val otherPlayer = queue.removeFirst()
//                val roomId = rooms.maxOfOrNull { it.roomId }?.plus(1) ?: 10
//                if (Random.nextBoolean()) {
//                    Room(roomId, otherPlayer, this)
//                } else {
//                    Room(roomId, this, otherPlayer)
//                }.also { rooms.add(it) }
//            }
//
//            if (room == null) {
//                return@webSocket close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "room glitch..."))
//            }
//
//            val otherPlayer = if (outgoing == room.creator) {
//                room.joiner!!
//            } else {
//                room.creator
//            }
//            playGame(room, otherPlayer)
//        }
    }
}