package com.example.nonno_music_app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner // Importa LifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle // Importa Lifecycle
import androidx.lifecycle.LifecycleEventObserver // Importa Observer
import androidx.lifecycle.LifecycleOwner // Importa LifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.nonno_music_app.ui.theme.Nonno_music_appTheme
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() { // Non implementa più LifecycleOwner qui

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            Nonno_music_appTheme {
                val factory = MusicViewModelFactory(application)
                val viewModel: MusicViewModel = viewModel(factory = factory)


                // Gestione Permessi (invariato)
                val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Manifest.permission.READ_MEDIA_AUDIO
                } else {
                    Manifest.permission.READ_EXTERNAL_STORAGE
                }
                var hasPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
                    )
                }
                val launcher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                    onResult = { granted ->
                        hasPermission = granted
                        if (granted) {
                            viewModel.loadSongs()
                        }
                    }
                )

                LaunchedEffect(Unit) {
                    if (!hasPermission) {
                        launcher.launch(permission)
                    } else {
                        viewModel.loadSongs()
                    }
                }

                // UI Principale con Scaffold
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    topBar = {
                        TopAppBar(
                            title = { Text("Musica del Nonno", fontWeight = FontWeight.Bold) },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    },
                    bottomBar = {
                        PlayerControls(viewModel = viewModel)
                    }
                ) { innerPadding ->
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        if (hasPermission) {
                            val songs by viewModel.songs.collectAsStateWithLifecycle()
                            val currentSong by viewModel.currentlyPlaying.collectAsStateWithLifecycle()

                            if (songs.isEmpty()) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(16.dp)) {
                                    Text(
                                        "Nessun file MP3 trovato.\nAssicurati che ci siano canzoni nella memoria del telefono.",
                                        fontSize = 20.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                SongList(
                                    songs = songs,
                                    currentSong = currentSong,
                                    onSongClick = { song ->
                                        viewModel.playSong(song)
                                    }
                                )
                            }
                        } else {
                            PermissionRequestUI {
                                launcher.launch(permission)
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- SongList Invariata ---
@Composable
fun SongList(
    songs: List<Song>,
    currentSong: Song?,
    onSongClick: (Song) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(songs, key = { it.id }) { song ->
            val isPlaying = song.id == currentSong?.id
            SongItem(
                song = song,
                isPlaying = isPlaying,
                onClick = { onSongClick(song) }
            )
        }
    }
}


// --- SongItem Invariata ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongItem(song: Song, isPlaying: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isPlaying) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (isPlaying) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = "Brano musicale",
                modifier = Modifier.size(40.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                song.artist?.let {
                    Text(
                        text = it,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = (if (isPlaying) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.8f)
                    )
                }
            }
            if (isPlaying) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "In riproduzione",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}


// --- Modifiche a PlayerControls ---
@Composable
fun PlayerControls(viewModel: MusicViewModel) {
    val currentSong by viewModel.currentlyPlaying.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()

    // --- Recupera stati per la progress bar ---
    val currentPositionMs by viewModel.currentPositionMs.collectAsStateWithLifecycle()
    val totalDurationMs by viewModel.totalDurationMs.collectAsStateWithLifecycle()

    // Stato locale per gestire il drag dello Slider senza chiamare seek continuamente
    var sliderPosition by remember(currentPositionMs) { mutableFloatStateOf(currentPositionMs.toFloat()) }
    // Ricorda anche la canzone corrente per resettare lo slider al cambio brano
    LaunchedEffect(currentSong) {
        sliderPosition = currentPositionMs.toFloat()
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(WindowInsets.navigationBars.asPaddingValues()), // Padding per Nav Bar
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Column( // Usiamo Column per mettere Slider sopra i controlli
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp) // Padding generale
        ) {
            // --- Riga per Slider e Tempi ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formatTime(sliderPosition.toLong()), // Mostra tempo corrente dallo slider
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(50.dp), // Larghezza fissa per allineamento
                    textAlign = TextAlign.Center
                )
                Slider(
                    value = sliderPosition, // Usa posizione locale per visualizzazione durante drag
                    onValueChange = { newValue ->
                        // Aggiorna solo la posizione locale durante il trascinamento
                        sliderPosition = newValue
                    },
                    onValueChangeFinished = {
                        // Chiama seekTo solo quando l'utente rilascia il dito
                        viewModel.seekTo(sliderPosition.toLong())
                    },
                    valueRange = 0f..(totalDurationMs.toFloat().takeIf { it > 0f } ?: 1f), // Range da 0 a durata totale (o 1 se 0)
                    modifier = Modifier.weight(1f),
                    enabled = totalDurationMs > 0 && currentSong != null // Abilita solo se c'è un brano
                )
                Text(
                    text = formatTime(totalDurationMs), // Mostra tempo totale
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(50.dp), // Larghezza fissa
                    textAlign = TextAlign.Center
                )
            } // --- Fine Riga Slider ---

            Spacer(modifier = Modifier.height(4.dp)) // Piccolo spazio

            // --- Riga per Titolo e Pulsante Play/Pausa ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(70.dp), // Altezza leggermente ridotta per questa riga
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 16.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = currentSong?.title ?: "Nessun brano selezionato",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    currentSong?.artist?.let {
                        Text(
                            text = it,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = { viewModel.pauseResume() },
                    modifier = Modifier
                        .size(64.dp) // Leggermente più piccolo ma ancora grande
                        .clip(RoundedCornerShape(50)),
                    enabled = currentSong != null
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pausa" else "Play",
                        modifier = Modifier.size(44.dp), // Icona proporzionata
                        tint = if (currentSong != null) MaterialTheme.colorScheme.primary else Color.Gray
                    )
                }
            } // --- Fine Riga Titolo/Pulsante ---
        } // --- Fine Column principale ---
    }
}

// --- Funzione Helper per formattare il tempo ---
fun formatTime(milliseconds: Long): String {
    val minutes = TimeUnit.MILLISECONDS.toMinutes(milliseconds)
    val seconds = TimeUnit.MILLISECONDS.toSeconds(milliseconds) % 60
    return String.format("%02d:%02d", minutes, seconds)
}


// --- PermissionRequestUI Invariata ---
@Composable
fun PermissionRequestUI(onRequestPermission: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Permesso necessario",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Text(
                "Questa app ha bisogno del permesso per leggere i file musicali dal tuo dispositivo per poterli mostrare e riprodurre.",
                fontSize = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            Button(
                onClick = onRequestPermission,
                modifier = Modifier.height(60.dp).fillMaxWidth(0.7f)
            ) {
                Text("Dai il Permesso", fontSize = 18.sp)
            }
        }
    }
}