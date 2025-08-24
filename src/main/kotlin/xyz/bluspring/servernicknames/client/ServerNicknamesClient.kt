package xyz.bluspring.servernicknames.client

import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.network.chat.Component
import xyz.bluspring.servernicknames.ServerNicknames
import xyz.bluspring.servernicknames.ServerNicknames.Companion.nickname
import java.util.*

class ServerNicknamesClient : ClientModInitializer {
    override fun onInitializeClient() {
        val queuedNicknames = Collections.synchronizedMap(mutableMapOf<UUID, Component?>())

        ClientPlayNetworking.registerGlobalReceiver(ServerNicknames.SYNC_NICKNAMES) { client, handler, buf, responseSender ->
            val uuid = buf.readUUID()
            val nickname = if (buf.readBoolean())
                buf.readComponent()
            else null

            queuedNicknames[uuid] = nickname
        }

        ClientTickEvents.END_CLIENT_TICK.register {
            if (queuedNicknames.isNotEmpty()) {
                for ((uuid, nickname) in queuedNicknames) {
                    val player = it.level?.getPlayerByUUID(uuid) ?: continue
                    player.nickname = nickname
                }
            }
        }
    }
}