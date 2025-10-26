package com.example.nonno_music_app

import android.app.Application
import android.content.ContentUris
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import kotlin.math.log

class MusicViewModel(private val application: Application) : ViewModel() {

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    private val _currentlyPlaying = MutableStateFlow<Song?>(null)
    val currentlyPlaying: StateFlow<Song?> = _currentlyPlaying.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    // --- Nuovi Stati per la Progress Bar ---
    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _totalDurationMs = MutableStateFlow(0L)
    val totalDurationMs: StateFlow<Long> = _totalDurationMs.asStateFlow()
    // --- Fine Nuovi Stati ---

    private var mediaPlayer: MediaPlayer? = null
    private var progressUpdateJob: Job? = null // Job per la coroutine di aggiornamento progresso

    // --- Funzione di Scan Invariata ---
    fun loadSongs() {
        viewModelScope.launch(Dispatchers.IO) { // Usa Dispatchers.IO per query su disco
            val songList = mutableListOf<Song>()
            val collection =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }

            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
            )

            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.MIME_TYPE} = ?"
            val selectionArgs = arrayOf("audio/mpeg")
            val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

            try {
                application.contentResolver.query(
                    collection, projection, selection, selectionArgs, sortOrder
                )?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idColumn)
                        val title = cursor.getString(titleColumn)
                        val artist = cursor.getString(artistColumn)
                        val contentUri: Uri = ContentUris.withAppendedId(collection, id)
                        songList.add(Song(id, title, artist ?: "Sconosciuto", contentUri))
                    }
                }
                // Aggiorna sulla UI thread se necessario (qui Flow si occupa della concorrenza)
                _songs.value = songList
            } catch (e: Exception) {
                Log.e("MusicViewModel", "Error loading songs", e)
                _songs.value = emptyList() // Resetta in caso di errore
            }
        }
    }

    // --- Modifiche a playSong ---
    fun playSong(song: Song) {
        _currentlyPlaying.value = song
        _isPlaying.value = false // Inizialmente non sta suonando
        _currentPositionMs.value = 0L // Resetta posizione
        _totalDurationMs.value = 0L // Resetta durata
        stopProgressUpdates() // Ferma aggiornamenti precedenti

        mediaPlayer?.release()
        mediaPlayer = MediaPlayer().apply {
            try {
                setDataSource(application, song.contentUri)
                setOnPreparedListener { player ->
                    _totalDurationMs.value = player.duration.toLong() // Imposta durata totale
                    player.start()
                    _isPlaying.value = true
                    startProgressUpdates() // Avvia aggiornamenti progresso
                }
                setOnCompletionListener {
                    _isPlaying.value = false
                    _currentPositionMs.value = 0L // Resetta alla fine
                    // _currentlyPlaying.value = null // Decide se resettare o no
                    stopProgressUpdates() // Ferma aggiornamenti
                }
                setOnErrorListener { _, what, extra ->
                    Log.e("MusicViewModel", "MediaPlayer Error: what=$what, extra=$extra")
                    _isPlaying.value = false
                    _currentlyPlaying.value = null // Resetta su errore
                    _currentPositionMs.value = 0L
                    _totalDurationMs.value = 0L
                    stopProgressUpdates()
                    true // Indica che l'errore è stato gestito
                }
                prepareAsync()
            } catch (e: IOException) {
                Log.e("MusicViewModel", "Error setting data source for ${song.contentUri}", e)
                _currentlyPlaying.value = null
                _totalDurationMs.value = 0L
                mediaPlayer = null
            } catch (e: IllegalStateException) {
                Log.e("MusicViewModel", "Illegal State Exception during setup", e)
                _currentlyPlaying.value = null
                _totalDurationMs.value = 0L
                mediaPlayer = null
            }
        }
    }

    // --- Modifiche a pauseResume ---
    fun pauseResume() {
        mediaPlayer?.let {
            if (it.isPlaying) {
                it.pause()
                _isPlaying.value = false
                stopProgressUpdates() // Ferma aggiornamenti quando in pausa
            } else {
                if (_currentlyPlaying.value != null) {
                    try {
                        it.start()
                        _isPlaying.value = true
                        startProgressUpdates() // Riavvia aggiornamenti quando riprende
                    } catch (e: IllegalStateException) {
                        Log.e("MusicViewModel", "Error resuming playback", e)
                        // Potrebbe essere necessario ripreparare o resettare
                        _currentlyPlaying.value?.let { song -> playSong(song) }
                    }
                }
            }
        }
    }

    // --- Nuova Funzione per mettere in pausa (chiamata da Activity) ---
    fun forcePausePlayback() {
        mediaPlayer?.let {
            if (it.isPlaying) {
                it.pause()
                _isPlaying.value = false
                stopProgressUpdates()
                Log.d("MusicViewModel", "Playback paused due to app backgrounding.")
            }
        }
    }

    // --- Nuova Funzione per il Seek ---
    fun seekTo(positionMs: Long) {
        mediaPlayer?.let {
            // Assicurati che la posizione sia valida
            val newPosition = positionMs.coerceIn(0L, _totalDurationMs.value)
            try {
                it.seekTo(newPosition.toInt())
                // Aggiorna subito lo stato UI per dare feedback immediato
                _currentPositionMs.value = newPosition
            } catch (e: IllegalStateException) {
                Log.e("MusicViewModel", "Error seeking", e)
            }
        }
    }

    // --- Helper per avviare/fermare aggiornamenti progresso ---
    private fun startProgressUpdates() {
        stopProgressUpdates() // Assicura che non ci siano job duplicati
        if (_isPlaying.value) {
            progressUpdateJob = viewModelScope.launch {
                while (isActive && _isPlaying.value) { // Continua solo se attivo e in riproduzione
                    try {
                        mediaPlayer?.currentPosition?.toLong()?.let { currentPos ->
                            if (currentPos <= _totalDurationMs.value) { // Evita valori strani alla fine
                                _currentPositionMs.value = currentPos
                            }
                        }
                    } catch (e: IllegalStateException){
                        Log.w("MusicViewModel", "MediaPlayer state error during progress update", e)
                        // Potrebbe essere rilasciato o in stato non valido, ferma il loop
                        stopProgressUpdates()
                        break // Esci dal loop while
                    }
                    delay(500) // Aggiorna ogni 500ms
                }
            }
        }
    }

    private fun stopProgressUpdates() {
        progressUpdateJob?.cancel()
        progressUpdateJob = null
    }

    override fun onCleared() {
        super.onCleared()
        mediaPlayer?.release()
        mediaPlayer = null
        stopProgressUpdates() // Assicura che la coroutine sia cancellata
    }
}