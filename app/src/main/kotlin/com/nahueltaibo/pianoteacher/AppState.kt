package com.nahueltaibo.pianoteacher

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nahueltaibo.pianoteacher.content.Library
import com.nahueltaibo.pianoteacher.content.OwnSong
import com.nahueltaibo.pianoteacher.content.PieceRef
import com.nahueltaibo.pianoteacher.content.SongFilter
import com.nahueltaibo.pianoteacher.data.LESSON_XP
import com.nahueltaibo.pianoteacher.data.Profile
import com.nahueltaibo.pianoteacher.data.Progress
import com.nahueltaibo.pianoteacher.data.Store
import com.nahueltaibo.pianoteacher.data.stars
import com.nahueltaibo.pianoteacher.data.streak
import com.nahueltaibo.pianoteacher.data.xp
import com.nahueltaibo.pianoteacher.play.Mode
import java.time.LocalDate

const val PASS_MARK = 80
val ANIMALS = listOf("🦊" to "Fox", "🐼" to "Panda", "🦁" to "Lion", "🐸" to "Frog", "🐶" to "Dog", "🐱" to "Cat", "🐰" to "Rabbit", "🐻" to "Bear", "🐯" to "Tiger", "🐵" to "Monkey")

sealed interface Screen {
    data object Who : Screen
    data class Profiles(val selected: Long) : Screen
    data object Lessons : Screen
    data object Songs : Screen
    data object Progress : Screen
    data object Connect : Screen
    data object Credits : Screen
    data object Folder : Screen
    data class SongPage(val song: String) : Screen
    /** @param lesson the lesson this is part of, if any. @param mode how it starts, or null to leave it to [AppState.modeFor]. */
    data class Player(val piece: PieceRef, val lesson: Int?, val mode: Mode? = null) : Screen
    /**
     * @param before the best score before this one; in a lesson, the best in the same [mode].
     * @param next what follows in the lesson, once this piece is passed in Perform.
     * @param nowPerform the piece is passed in Learn, and only Perform is left.
     */
    data class Results(
        val piece: PieceRef, val title: String, val lesson: Int?, val percent: Int, val before: Int?, val xp: Int, val next: PieceRef?,
        val mode: Mode, val nowPerform: Boolean = false,
    ) : Screen
    data class LessonDone(val lesson: Int, val stars: Int, val xp: Int) : Screen
}

/** Who is playing, where they are in the app, and what happens when they finish something. */
class AppState(library: Library, private val store: Store, private val prefs: SharedPreferences, val today: () -> LocalDate = LocalDate::now) {
    private val stack = mutableStateListOf<Screen>(Screen.Who)
    val screen get() = stack.last()

    var library by mutableStateOf(library)
        private set
    private var waiting: List<OwnSong>? = null

    /** Puts the family's own songs in the library. A song being played finishes first, so its name and level stay. */
    fun useSongs(own: List<OwnSong>) { waiting = own; settle() }

    private fun settle() {
        if (screen is Screen.Player) return
        waiting?.let { if (it.isNotEmpty() || library.songs.any { s -> s.own }) library = library.with(it) }
        waiting = null
    }

    private inline fun go(move: () -> Unit) { move(); settle() }

    fun has(piece: PieceRef) = piece is PieceRef.Drill || library.version(piece) != null

    var profiles by mutableStateOf(store.profiles())
        private set
    var profile by mutableStateOf<Profile?>(null)
        private set
    var progress by mutableStateOf(Progress())
        private set
    var filter by mutableStateOf(SongFilter())
    var mode by mutableStateOf(Mode.LEARN)
        private set
    var speed by mutableStateOf(80)
        private set
    var letters by mutableStateOf(true)
        private set

    val lessonsLeft get() = progress.lesson <= library.lessons.size
    val streak get() = streak(progress.daysPlayed(), today())

    fun open(screen: Screen) = go { stack += screen }

    /** @return false when there is nowhere to go back to. */
    fun back(): Boolean {
        if (stack.size == 1) return false
        go { stack.removeAt(stack.lastIndex) }
        return true
    }

    /** Switches between the three main screens, which don't pile up. */
    fun tab(screen: Screen) = go {
        stack.clear()
        stack += listOf(Screen.Who, screen)
    }

    fun who() = go { stack.clear(); stack += Screen.Who }

    // Profiles

    fun choose(p: Profile) {
        profile = p
        progress = store.progress(p.id)
        filter = SongFilter()
        mode = if (prefs.getBoolean("perform:${p.id}", false)) Mode.PERFORM else Mode.LEARN
        speed = prefs.getInt("speed:${p.id}", 80)
        letters = prefs.getBoolean("letters:${p.id}", true)
        tab(Screen.Lessons)
    }

    fun lessonOf(p: Profile) = store.progress(p.id).lesson

    fun addProfile() {
        val animal = ANIMALS.map { it.first }.let { all -> all.firstOrNull { a -> profiles.none { it.animal == a } } ?: all.first() }
        select(store.addProfile("", animal))
    }

    fun select(id: Long) {
        profiles = store.profiles()
        if (screen is Screen.Profiles) stack.removeAt(stack.lastIndex)
        stack += Screen.Profiles(id)
    }

    fun edit(p: Profile) {
        store.updateProfile(p.id, p.name, p.animal)
        profiles = store.profiles()
    }

    fun delete(p: Profile) {
        store.deleteProfile(p.id)
        prefs.edit().remove("perform:${p.id}").remove("speed:${p.id}").remove("letters:${p.id}").apply()
        if (profile?.id == p.id) profile = null
        select(store.profiles().first().id)
    }

    // How to play

    fun changeMode(m: Mode) { mode = m; prefs.edit().putBoolean("perform:${profile?.id}", m == Mode.PERFORM).apply() }
    fun changeSpeed(s: Int) { speed = s.coerceIn(40, 120); prefs.edit().putInt("speed:${profile?.id}", speed).apply() }
    fun changeLetters(on: Boolean) { letters = on; prefs.edit().putBoolean("letters:${profile?.id}", on).apply() }

    // Playing

    /** Starts a lesson where the player left it, or from the top if it was already passed. */
    fun startLesson(number: Int) {
        val pieces = library.lesson(number)?.pieces ?: return
        val from = if (number < progress.lesson) null else pieces.firstOrNull { !passed(it) }
        open(Screen.Player(from ?: pieces.first(), number))
    }

    /** How a piece starts. In a lesson that's Learn until it's passed there, whatever the player's setting is. */
    fun modeFor(at: Screen.Player) = at.mode ?: when {
        at.lesson == null -> mode
        passed(at.piece, Mode.LEARN) || passed(at.piece) -> Mode.PERFORM
        else -> Mode.LEARN
    }

    fun playSong(song: String, version: String) = open(Screen.Player(PieceRef.OfSong(song, version), null))

    /** Only Perform passes a piece. Learn waits for every note, so it just gets the player ready. */
    private fun passed(p: PieceRef, mode: Mode = Mode.PERFORM) = (progress.best(p, mode) ?: 0) >= PASS_MARK

    fun title(piece: PieceRef) = when (piece) {
        is PieceRef.Drill -> "Drill ${piece.index + 1}"
        is PieceRef.OfSong -> library.song(piece.song)?.title.orEmpty()
    }

    fun played(seconds: Int) {
        val id = profile?.id ?: return
        store.addSeconds(id, today(), seconds)
        progress = store.progress(id)
    }

    /** Saves a finished piece. @return the screen that shows how it went. */
    fun finish(player: Screen.Player, playedIn: Mode, percent: Int): Screen {
        val id = checkNotNull(profile).id
        val piece = player.piece
        val before = if (player.lesson == null) progress.best(piece) else progress.best(piece, playedIn)
        val earned = xp(percent, library.version(piece)?.level ?: 1)
        store.savePlay(id, piece, playedIn, percent, earned)
        progress = store.progress(id)
        val lesson = player.lesson
        var next: PieceRef? = null
        if (lesson != null && passed(piece)) {
            val pieces = checkNotNull(library.lesson(lesson)).pieces
            next = if (lesson < progress.lesson) pieces.getOrNull(pieces.indexOf(piece) + 1) else pieces.firstOrNull { !passed(it) }
            if (next == null && playedIn == Mode.PERFORM && percent >= PASS_MARK) {
                val stars = stars(pieces.sumOf { progress.best(it, Mode.PERFORM) ?: 0 } / pieces.size)
                val first = store.passLesson(id, lesson, stars, LESSON_XP)
                progress = store.progress(id)
                return Screen.LessonDone(lesson, stars, earned + if (first) LESSON_XP else 0)
            }
        }
        val nowPerform = lesson != null && playedIn == Mode.LEARN && passed(piece, Mode.LEARN) && !passed(piece)
        return Screen.Results(piece, title(piece), lesson, percent, before, earned, next, playedIn, nowPerform)
    }

    /** Puts [screen] in place of the current one, so going back skips it. */
    fun replace(screen: Screen) = go { stack.removeAt(stack.lastIndex); stack += screen }
}
