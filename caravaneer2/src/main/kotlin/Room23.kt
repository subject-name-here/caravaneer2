package com.unicorns.invisible

import io.ktor.server.application.Application
import io.ktor.server.routing.routing
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import kotlinx.atomicfu.atomic
import kotlinx.coroutines.delay
import java.util.Collections
import kotlin.text.toBooleanStrictOrNull
import kotlin.text.toIntOrNull


data class RoomPlayer(
    val session: DefaultWebSocketServerSession,
    val deckSize: Int,
)
data class Room23(
    val roomId: Int,
    val isCustomDeck: Boolean,
    val isWild: Boolean,
    val creator: RoomPlayer,
    var joiner: RoomPlayer? = null,
) {
    val creatorNotification = atomic<Boolean?>(null)
}
val rooms23 = Collections.synchronizedList(mutableListOf<Room23>())


const val CONTACT_MESSAGE_PREFIX = "CONTACT.#"
const val CONTACT_MESSAGE_INFIX = "##"
suspend fun DefaultWebSocketServerSession.playGame23(room: Room23, otherPlayer: RoomPlayer) {
    val message = CONTACT_MESSAGE_PREFIX
    val isCreatorFirst = room.creator.deckSize >= room.joiner!!.deckSize
    if (this == room.creator) {
        outgoing.send(Frame.Text(
            message + room.joiner!!.deckSize + CONTACT_MESSAGE_INFIX + if (isCreatorFirst) "Y" else "N"
        ))
    } else {
        outgoing.send(Frame.Text(
            message + room.creator.deckSize + CONTACT_MESSAGE_INFIX + if (isCreatorFirst) "N" else "Y"
        ))
    }

    for (frame in incoming) {
        if (frame is Frame.Text) {
            otherPlayer.session.outgoing.send(frame)
        }
    }

    rooms23.remove(room)
}


fun Application.configureRoomService23() {
    routing {
        webSocket("/game23/enter/{roomId}/{ww}/{cd}/{ds}") {
            val roomId = call.parameters["roomId"]?.toIntOrNull() ?: return@webSocket close(
                CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "bad room id.")
            )
            val ww = call.parameters["ww"]?.toBooleanStrictOrNull() ?: return@webSocket close(
                CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "bad parameter ww.")
            )
            val cd = call.parameters["cd"]?.toBooleanStrictOrNull() ?: return@webSocket close(
                CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "bad parameter cd.")
            )
            val deckSize = call.parameters["ds"]?.toIntOrNull() ?: return@webSocket close(
                CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "bad parameter ds.")
            )

            val room = rooms23.find { it.roomId == roomId }
            if (room != null) {
                if (room.joiner == null) {
                    room.joiner = RoomPlayer(this, deckSize)
                    room.creatorNotification.getAndSet(true)

                    playGame23(room, room.creator)
                } else {
                    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "room is full already."))
                }
            } else {
                val room = Room23(roomId, ww, cd, RoomPlayer(this, deckSize))
                rooms23.add(room)

                repeat(57) {
                    if (room.creatorNotification.value != null) {
                        return@repeat
                    }
                    delay(1000L)
                }

                if (room.creatorNotification.value != true) {
                    rooms23.remove(room)
                    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "but nobody came."))
                    return@webSocket
                }

                playGame23(room, room.joiner!!)
            }
        }
    }
}