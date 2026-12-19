package me.clearedSpore.sporeAPI.nametag

import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.NameTagVisibility
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.ScoreBoardTeamInfo
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams.TeamMode
import java.util.concurrent.ConcurrentHashMap

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.



internal class NametagTeams {

    private class Team(var info: ScoreBoardTeamInfo, val members: MutableSet<String>) {
        var visibility: NameTagVisibility = info.tagVisibility
        var hidden = false
    }

    private class Viewer {
        val teams = HashMap<String, Team>()
        val teamOf = HashMap<String, String>()
    }

    private val viewers = ConcurrentHashMap<User, Viewer>()
    private val names = ConcurrentHashMap.newKeySet<String>()

    fun handle(user: User, packet: WrapperPlayServerTeams): Boolean {
        val viewer = viewers.computeIfAbsent(user) { Viewer() }
        val id = packet.teamName

        synchronized(viewer) {
            when (packet.teamMode) {
                TeamMode.CREATE -> {
                    val info = packet.teamInfo.orElse(null) ?: return false
                    val team = Team(info, HashSet())
                    viewer.teams[id] = team
                    viewer.join(id, team, packet.players)
                    return team.members.any(names::contains) && team.hide()
                }

                TeamMode.UPDATE -> {
                    val info = packet.teamInfo.orElse(null) ?: return false
                    val team = viewer.teams[id] ?: return false
                    team.info = info
                    team.visibility = info.tagVisibility
                    return team.hidden && team.hide()
                }

                TeamMode.ADD_ENTITIES -> {
                    val team = viewer.teams[id] ?: return false
                    viewer.join(id, team, packet.players)
                    if (!team.hidden && packet.players.any(names::contains) && team.hide()) send(user, id, team)
                }

                TeamMode.REMOVE_ENTITIES -> {
                    viewer.teams[id]?.members?.removeAll(packet.players.toSet())
                    packet.players.forEach { viewer.teamOf.remove(it, id) }
                }

                TeamMode.REMOVE -> viewer.teams.remove(id)?.members?.forEach { viewer.teamOf.remove(it, id) }

                else -> Unit
            }
        }

        return false
    }

    fun hide(name: String) {
        if (!names.add(name)) return

        viewers.forEach { (user, viewer) ->
            synchronized(viewer) {
                val id = viewer.teamOf[name] ?: return@synchronized
                val team = viewer.teams[id] ?: return@synchronized
                if (!team.hidden && team.hide()) send(user, id, team)
            }
        }
    }

    fun unhide(name: String) {
        names.remove(name)
    }

    fun forget(user: User) {
        viewers.remove(user)
    }

    fun restore() {
        viewers.forEach { (user, viewer) ->
            synchronized(viewer) {
                viewer.teams.forEach { (id, team) ->
                    if (!team.hidden || team.info.tagVisibility == team.visibility) return@forEach
                    team.info.tagVisibility = team.visibility
                    send(user, id, team)
                }
            }
        }
        viewers.clear()
        names.clear()
    }

    private fun Viewer.join(id: String, team: Team, players: Collection<String>) {
        for (name in players) {
            val previous = teamOf.put(name, id)
            if (previous != null && previous != id) teams[previous]?.members?.remove(name)
            team.members += name
        }
    }

    private fun Team.hide(): Boolean {
        hidden = true
        if (info.tagVisibility == NameTagVisibility.NEVER) return false
        info.tagVisibility = NameTagVisibility.NEVER
        return true
    }

    private fun send(user: User, id: String, team: Team) =
        user.sendPacketSilently(WrapperPlayServerTeams(id, TeamMode.UPDATE, team.info, emptyList()))
}
