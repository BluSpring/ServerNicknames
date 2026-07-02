package xyz.bluspring.servernicknames

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.serialization.Codec
import de.phyrone.brig.wrapper.literal
import de.phyrone.brig.wrapper.runs
import me.lucko.fabric.api.permissions.v0.Permissions
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.commands.arguments.ComponentArgument
import net.minecraft.commands.arguments.EntityArgument
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.permissions.PermissionLevel
import net.minecraft.world.entity.player.Player
import xyz.bluspring.servernicknames.packet.SyncNicknamesPacket
import java.io.File
import java.util.Optional

class ServerNicknames : ModInitializer {
    companion object {
        val NICKNAME = AttachmentRegistry.create(Identifier.fromNamespaceAndPath("servernicknames", "nickname")) {
            it.persistent(ComponentSerialization.CODEC)
//                .syncWith(ComponentSerialization.STREAM_CODEC, AttachmentSyncPredicate.all())
        }

        val SYNC_NICKNAMES = Identifier.fromNamespaceAndPath("servernicknames", "sync")

        var Player.nickname: Component?
            get() {
                if (!this.hasAttached(NICKNAME))
                    return null

                return this.getAttached(NICKNAME)!!
            }
            set(value) {
                if (value == null)
                    this.removeAttached(NICKNAME)
                else
                    this.setAttached(NICKNAME, value)

                if (this is ServerPlayer) {
                    for (player in this.level().server!!.playerList.players) {
                        player.connection.send(ClientboundPlayerInfoUpdatePacket(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME, this))
                        this.syncNickname(player)
                    }
                }
            }

        fun Player.syncNickname(player: ServerPlayer) {
            ServerPlayNetworking.send(player, SyncNicknamesPacket(this.uuid, Optional.ofNullable(this.nickname)))
        }
    }

    override fun onInitialize() {
        var existing = JsonObject()
        val fakeNamesData = File("fakename_data.json")

        if (fakeNamesData.exists()) {
            existing = JsonParser.parseReader(fakeNamesData.reader()).asJsonObject
        }

        PayloadTypeRegistry.playS2C().register(SyncNicknamesPacket.TYPE, SyncNicknamesPacket.CODEC)

        ServerPlayConnectionEvents.JOIN.register { listener, sender, server ->
            try {
                if (existing.has(listener.player.uuid.toString())) {
                    listener.player.nickname = Component.literal(existing.get(listener.player.uuid.toString()).asString)

                    existing.remove(listener.player.uuid.toString())
                    fakeNamesData.writeText(existing.toString())
                }

                for (player in server.playerList.players) {
                    player.syncNickname(listener.player)
                    listener.player.syncNickname(player)
                }
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        }

        CommandRegistrationCallback.EVENT.register { dispatcher, registryAccess, environment ->
            dispatcher.literal("nick") {
                literal("set") {
                    argument("name", StringArgumentType.string()) {
                        require { this.permissions().hasPermission() }
                        require { Permissions.check(this, "servernicknames.commands.nick.set", true) }

                        argument("player", EntityArgument.players()) {
                            require { Permissions.check(this, "servernicknames.commands.nick.set.player", PermissionLevel.GAMEMASTERS) }
                            runs { ctx ->
                                val name = StringArgumentType.getString(ctx, "name")
                                val players = EntityArgument.getPlayers(ctx, "player")

                                for (player in players) {
                                    player.nickname = Component.literal(name)
                                }

                                ctx.source.sendSystemMessage(Component.literal("Set ${if (players.size > 1) "${players.size} players" else "${players.first().gameProfile.name}'s"} nickname to $name"))
                            }
                        }

                        runs { ctx ->
                            val name = StringArgumentType.getString(ctx, "name")

                            if (!ctx.source.isPlayer) {
                                ctx.source.sendFailure(Component.literal("You are not a player!"))
                                return@runs
                            }

                            ctx.source.playerOrException.nickname = Component.literal(name)
                            ctx.source.sendSystemMessage(Component.literal("Set own nickname to $name"))
                        }
                    }
                }

                literal("setraw") {
                    require { Permissions.check(this, "servernicknames.commands.nick.setraw", PermissionLevel.GAMEMASTERS) }

                    argument("name", ComponentArgument.textComponent(registryAccess)) {
                        argument("player", EntityArgument.players()) {
                            require { Permissions.check(this, "servernicknames.commands.nick.setraw.player", PermissionLevel.GAMEMASTERS) }
                            runs { ctx ->
                                val name = ComponentArgument.getResolvedComponent(ctx, "name")
                                val players = EntityArgument.getPlayers(ctx, "player")

                                for (player in players) {
                                    player.nickname = name
                                }

                                ctx.source.sendSystemMessage(Component.literal("Set ${if (players.size > 1) "${players.size} players" else "${players.first().gameProfile.name}'s"} nickname to ").append(name))
                            }
                        }

                        runs { ctx ->
                            val name = ComponentArgument.getResolvedComponent(ctx, "name")

                            if (!ctx.source.isPlayer) {
                                ctx.source.sendFailure(Component.literal("You are not a player!"))
                                return@runs
                            }

                            ctx.source.playerOrException.nickname = name
                            ctx.source.sendSystemMessage(Component.literal("Set own nickname to ").append(name))
                        }
                    }
                }

                literal("get") {
                    require { Permissions.check(this, "servernicknames.commands.nick.get", true) }

                    argument("player", EntityArgument.player()) {
                        require { Permissions.check(this, "servernicknames.commands.nick.get.player", true) }

                        runs { ctx ->
                            val player = EntityArgument.getPlayer(ctx, "player")

                            if (player.nickname == null) {
                                ctx.source.sendFailure(Component.literal("${player.gameProfile.name} doesn't have a nickname!"))
                                return@runs
                            }

                            ctx.source.sendSystemMessage(Component.literal("Nickname of ${player.gameProfile.name} is ").append(player.nickname!!))
                        }
                    }

                    runs { ctx ->
                        if (!ctx.source.isPlayer) {
                            ctx.source.sendFailure(Component.literal("You are not a player!"))
                            return@runs
                        }

                        if (ctx.source.playerOrException.nickname == null) {
                            ctx.source.sendFailure(Component.literal("You do not have a nickname!"))
                            return@runs
                        }

                        ctx.source.sendSystemMessage(Component.literal("Your nickname is set to ").append(ctx.source.playerOrException.nickname!!))
                    }
                }

                literal("realname") {
                    require { Permissions.check(this, "servernicknames.commands.nick.realname", true) }

                    argument("nickname", StringArgumentType.string()) {
                        suggest { ctx ->
                            for (player in ctx.source.server.playerList.players) {
                                if (player.nickname != null)
                                    this.suggest(player.nickname!!.string)
                            }
                        }
                        runs { ctx ->
                            val nickname = StringArgumentType.getString(ctx, "nickname")

                            var results = 0
                            for (player in ctx.source.server.playerList.players) {
                                if (player.nickname != null && player.nickname!!.string == nickname) {
                                    ctx.source.sendSystemMessage(Component.literal("The real name of ").append(player.nickname!!).append(" is ${player.gameProfile.name}."))
                                    results++
                                }
                            }

                            if (results == 0)
                                ctx.source.sendFailure(Component.literal("Could not find a player by that name!"))
                        }
                    }
                }

                literal("reset") {
                    require { Permissions.check(this, "servernicknames.commands.nick.reset", true) }

                    argument("player", EntityArgument.players()) {
                        require { Permissions.check(this, "servernicknames.commands.nick.reset.player", PermissionLevel.GAMEMASTERS) }

                        runs { ctx ->
                            val players = EntityArgument.getPlayers(ctx, "player")

                            for (player in players) {
                                player.nickname = null
                            }

                            ctx.source.sendSystemMessage(Component.literal("Reset nickname of ${if (players.size > 1) "${players.size} players" else "${players.first().gameProfile.name}"} to default."))
                        }
                    }

                    runs { ctx ->
                        if (!ctx.source.isPlayer) {
                            ctx.source.sendFailure(Component.literal("You are not a player!"))
                            return@runs
                        }

                        ctx.source.playerOrException.nickname = null
                        ctx.source.sendSystemMessage(Component.literal("Reset own nickname to default."))
                    }
                }
            }
        }
    }
}
