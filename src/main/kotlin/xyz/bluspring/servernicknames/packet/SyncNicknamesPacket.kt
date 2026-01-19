package xyz.bluspring.servernicknames.packet

import net.minecraft.core.UUIDUtil
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.Identifier
import xyz.bluspring.servernicknames.ServerNicknames
import java.util.Optional
import java.util.UUID

data class SyncNicknamesPacket(
    val player: UUID,
    val nickname: Optional<Component>
) : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> {
        return TYPE
    }
    
    companion object {
        val TYPE = CustomPacketPayload.Type<SyncNicknamesPacket>(ServerNicknames.SYNC_NICKNAMES)
        val CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, SyncNicknamesPacket::player,
            ComponentSerialization.OPTIONAL_STREAM_CO DEC, SyncNicknamesPacket::nickname,
            ::SyncNicknamesPacket
        )
    }
}
