package xyz.bluspring.servernicknames.client

import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.network.chat.Component
import xyz.bluspring.servernicknames.ServerNicknames
import xyz.bluspring.servernicknames.ServerNicknames.Companion.nickname
import xyz.bluspring.servernicknames.packet.SyncNicknamesPacket
import java.util.*

class ServerNicknamesClient : ClientModInitializer {
    override fun onInitializeClient() {
        val queuedNicknames = Collections.synchronizedMap(mutableMapOf<UUID, Component?>())

        ClientPlayNetworking.registerGlobalReceiver(SyncNicknamesPacket.TYPE) { packet, ctx ->
            val uuid = packet.player
            val nickname = packet.nickname.orElse(null)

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