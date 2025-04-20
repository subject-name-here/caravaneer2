package com.unicorns.invisible

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.sql.Connection
import java.sql.Statement


@Serializable
data class PlayerMessage(val playerId: String, val message: String)

class MessageService(private val connection: Connection) {
    companion object {
        private const val CREATE_TABLE_CITIES =
            "CREATE TABLE MESSAGES (ID SERIAL PRIMARY KEY, PLAYER_ID VARCHAR(255), MESSAGE VARCHAR(2048));"
        private const val INSERT_MESSAGE = "INSERT INTO MESSAGES (PLAYER_ID, MESSAGE) VALUES (?, ?)"
        private const val SELECT_ALL = "SELECT * FROM MESSAGES;"

    }

    init {
        val statement = connection.createStatement()
        statement.executeUpdate(CREATE_TABLE_CITIES)
    }

    // Create new city
    suspend fun create(msg: PlayerMessage): Int = withContext(Dispatchers.IO) {
        val statement = connection.prepareStatement(INSERT_MESSAGE, Statement.RETURN_GENERATED_KEYS)
        statement.setString(1, msg.playerId)
        statement.setString(2, msg.message)
        statement.executeUpdate()

        val generatedKeys = statement.generatedKeys
        if (generatedKeys.next()) {
            return@withContext generatedKeys.getInt(1)
        } else {
            throw Exception("Unable to retrieve the id of the newly inserted message")
        }
    }

    // Read a city
    suspend fun read(): List<PlayerMessage> = withContext(Dispatchers.IO) {
        val statement = connection.prepareStatement(SELECT_ALL)
        val resultSet = statement.executeQuery()

        val messages = mutableListOf<PlayerMessage>()
        while (resultSet.next()) {
            val id = resultSet.getString("PLAYER_ID")
            val msg = resultSet.getString("MESSAGE")
            messages.add(PlayerMessage(id, msg))
        }

        return@withContext messages
    }
}