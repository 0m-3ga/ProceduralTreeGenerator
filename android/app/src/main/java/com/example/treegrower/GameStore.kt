package com.example.treegrower

import android.content.Context
import org.example.treegrowthsimulation.tree.TreeSpecies

/** Keeps the game on the phone, so it is still there next time the app opens. */
class GameStore(context: Context) {

    private val prefs = context.getSharedPreferences("tree_game", Context.MODE_PRIVATE)

    fun load(): GameState {

        if (!prefs.getBoolean("planted", false)) {
            return GameState()
        }

        val lastCare = HashMap<String, Long>()

        for (action in CareAction.values()) {
            val time = prefs.getLong("last_" + action.name, 0L)

            if (time > 0L) {
                lastCare[action.name] = time
            }
        }

        return GameState(
            planted = true,
            name = prefs.getString("name", "") ?: "",
            speciesName = prefs.getString("species", TreeSpecies.OAK.name) ?: TreeSpecies.OAK.name,
            seed = prefs.getLong("seed", 0L),
            exp = prefs.getInt("exp", 0),
            lastCare = lastCare,
            streak = prefs.getInt("streak", 0),
            lastCheckInDay = prefs.getLong("check_in_day", -1L),
            leafSkin = prefs.getString("skin", LeafSkin.NATURAL.name) ?: LeafSkin.NATURAL.name
        )
    }

    fun save(state: GameState) {

        val editor = prefs.edit()

        editor.putBoolean("planted", state.planted)
        editor.putString("name", state.name)
        editor.putString("species", state.speciesName)
        editor.putLong("seed", state.seed)
        editor.putInt("exp", state.exp)
        editor.putInt("streak", state.streak)
        editor.putLong("check_in_day", state.lastCheckInDay)
        editor.putString("skin", state.leafSkin)

        for (action in CareAction.values()) {
            editor.putLong("last_" + action.name, state.lastCare[action.name] ?: 0L)
        }

        editor.apply()
    }
}
