package com.example.myapplication

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.*
import androidx.annotation.OptIn as AndroidXOptIn
import kotlin.OptIn as KotlinOptIn
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.example.myapplication.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class VideoViewModel : ViewModel() {
    private val _videos = MutableStateFlow<List<VideoItem>>(emptyList())
    val videos = _videos.asStateFlow()

    fun loadVideos(contentResolver: android.content.ContentResolver) {
        if (_videos.value.isNotEmpty()) return
        
        viewModelScope.launch(Dispatchers.IO) {
            val videoList = mutableListOf<VideoItem>()
            val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI

            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DURATION
            )

            contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val name = cursor.getString(nameColumn)
                    val duration = cursor.getLong(durationColumn)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)

                    videoList.add(VideoItem(id, name, contentUri, duration.toInt()))
                }
            }
            _videos.value = videoList
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val viewModel: VideoViewModel = viewModel()
                val videos by viewModel.videos.collectAsState()
                val context = LocalContext.current
                
                var hasPermission by remember {
                    mutableStateOf(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
                        } else {
                            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                        }
                    )
                }

                val launcher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { isGranted ->
                    hasPermission = isGranted
                }

                LaunchedEffect(hasPermission) {
                    if (hasPermission) {
                        viewModel.loadVideos(context.contentResolver)
                    }
                }

                if (hasPermission) {
                    val navController = rememberNavController()
                    NavHost(navController = navController, startDestination = "grid") {
                        composable("grid") {
                            VideoGridScreen(videos) { index ->
                                navController.navigate("player/$index")
                            }
                        }
                        composable(
                            "player/{startIndex}",
                            arguments = listOf(navArgument("startIndex") { type = NavType.IntType })
                        ) { backStackEntry ->
                            val startIndex = backStackEntry.arguments?.getInt("startIndex") ?: 0
                            VideoPagerScreen(
                                videos = videos,
                                startIndex = startIndex,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Permission required to access videos")
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = {
                                val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    Manifest.permission.READ_MEDIA_VIDEO
                                } else {
                                    Manifest.permission.READ_EXTERNAL_STORAGE
                                }
                                launcher.launch(permission)
                            }) {
                                Text("Grant Permission")
                            }
                        }
                    }
                }
            }
        }
    }
}

@KotlinOptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoGridScreen(videos: List<VideoItem>, onVideoClick: (Int) -> Unit) {
    var columnCount by remember { mutableIntStateOf(2) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Local Videos") },
                actions = {
                    IconButton(onClick = { if (columnCount > 1) columnCount-- }) {
                        Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In (Fewer columns)")
                    }
                    IconButton(onClick = { if (columnCount < 5) columnCount++ }) {
                        Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out (More columns)")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (videos.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("No videos found on device")
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columnCount),
                contentPadding = PaddingValues(8.dp),
                modifier = Modifier.padding(innerPadding)
            ) {
                itemsIndexed(videos) { index, video ->
                    VideoGridItem(video = video) {
                        onVideoClick(index)
                    }
                }
            }
        }
    }
}

@Composable
fun VideoGridItem(video: VideoItem, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .padding(4.dp)
            .aspectRatio(1f)
            .clickable { onClick() }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(video.videoUrl)
                    .decoderFactory(VideoFrameDecoder.Factory())
                    .crossfade(true)
                    .build(),
                contentDescription = video.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            
            // Scrim for text readability
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.3f))
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = video.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatTime(video.duration.toLong(), video.duration.toLong()),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
    }
}

@Composable
fun VideoPagerScreen(videos: List<VideoItem>, startIndex: Int, onBack: () -> Unit) {
    val pagerState = rememberPagerState(initialPage = startIndex, pageCount = { videos.size })
    val coroutineScope = rememberCoroutineScope()
    var autoScrollEnabled by remember { mutableStateOf(true) }
    var isPagingEnabled by remember { mutableStateOf(true) }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            userScrollEnabled = isPagingEnabled
        ) { page ->
            VideoPlayerItem(
                video = videos[page],
                isCurrentPage = pagerState.currentPage == page,
                onVideoEnded = {
                    if (autoScrollEnabled && page < videos.size - 1) {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(page + 1)
                        }
                    }
                },
                onScaleChanged = { scale ->
                    if (pagerState.currentPage == page) {
                        isPagingEnabled = scale <= 1f
                    }
                }
            )
        }

        // Overlays
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(16.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.3f), shape = CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Auto-scroll toggle
            FilterChip(
                selected = autoScrollEnabled,
                onClick = { autoScrollEnabled = !autoScrollEnabled },
                label = { Text("Auto-scroll", color = Color.White, fontSize = 10.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    containerColor = Color.Black.copy(alpha = 0.3f)
                ),
                border = null,
                modifier = Modifier.height(32.dp)
            )
        }
    }
}

@AndroidXOptIn(UnstableApi::class)
@Composable
fun VideoPlayerItem(
    video: VideoItem,
    isCurrentPage: Boolean,
    onVideoEnded: () -> Unit,
    onScaleChanged: (Float) -> Unit
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(video.duration.toLong()) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    var isUiVisible by remember { mutableStateOf(true) }
    var lastInteractionTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    
    // Auto-hide UI after 3 seconds of inactivity
    LaunchedEffect(isUiVisible, isPlaying, lastInteractionTime) {
        if (isUiVisible && isPlaying) {
            delay(3000)
            isUiVisible = false
        }
    }
    
    // Zoom/Pan State
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }

    LaunchedEffect(scale) {
        onScaleChanged(scale)
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    // Listener for auto-scroll
    val listener = remember {
        object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    onVideoEnded()
                }
            }
        }
    }

    LaunchedEffect(exoPlayer) {
        exoPlayer.addListener(listener)
    }

    LaunchedEffect(video.videoUrl) {
        val mediaItem = MediaItem.fromUri(video.videoUrl)
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
    }

    LaunchedEffect(isCurrentPage, isPlaying) {
        if (isCurrentPage && isPlaying) {
            exoPlayer.play()
            while (true) {
                if (sliderPosition == null) {
                    currentPosition = exoPlayer.currentPosition
                }
                if (exoPlayer.duration > 0) duration = exoPlayer.duration
                delay(500)
            }
        } else {
            exoPlayer.pause()
        }
    }

    LaunchedEffect(isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(modifier = Modifier
        .fillMaxSize()
        .pointerInput(Unit) {
            detectTapGestures(
                onTap = {
                    isUiVisible = !isUiVisible
                    lastInteractionTime = System.currentTimeMillis()
                },
                onDoubleTap = {
                    if (scale > 1f) {
                        scale = 1f
                        offset = androidx.compose.ui.geometry.Offset.Zero
                    } else {
                        scale = 2.5f
                    }
                    lastInteractionTime = System.currentTimeMillis()
                }
            )
        }
        .pointerInput(Unit) {
            detectTransformGestures { _, pan, zoom, _ ->
                scale = (scale * zoom).coerceIn(1f, 5f)
                if (scale > 1f) {
                    offset += pan
                } else {
                    offset = androidx.compose.ui.geometry.Offset.Zero
                }
                lastInteractionTime = System.currentTimeMillis()
            }
        }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    this.resizeMode = resizeMode
                    keepScreenOn = true
                }
            },
            update = { view ->
                view.resizeMode = resizeMode
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )

        // Center Play/Pause indication
        if (!isPlaying && isUiVisible) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                    .align(Alignment.Center)
                    .clickable { isPlaying = true }
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier.size(48.dp).align(Alignment.Center)
                )
            }
        }

        // UI Overlays
        if (isUiVisible) {
            // Top End Buttons
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(16.dp)
                    .align(Alignment.TopEnd),
                horizontalAlignment = Alignment.End
            ) {
                IconButton(
                    onClick = {
                        isPlaying = !isPlaying
                        lastInteractionTime = System.currentTimeMillis()
                    },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.3f), shape = CircleShape)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White
                    )
                }
                
                Spacer(modifier = Modifier.height(8.dp))

                IconButton(
                    onClick = {
                        resizeMode = if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        lastInteractionTime = System.currentTimeMillis()
                    },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.3f), shape = CircleShape)
                ) {
                    Icon(
                        imageVector = if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT)
                            Icons.Default.Fullscreen else Icons.Default.FullscreenExit,
                        contentDescription = "Toggle Resize Mode",
                        tint = Color.White
                    )
                }
                
                Spacer(modifier = Modifier.height(8.dp))

                IconButton(
                    onClick = { 
                        isMuted = !isMuted
                        lastInteractionTime = System.currentTimeMillis()
                    },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.3f), shape = CircleShape)
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Mute",
                        tint = Color.White
                    )
                }

                if (scale > 1f) {
                    Spacer(modifier = Modifier.height(8.dp))
                    IconButton(
                        onClick = { 
                            scale = 1f
                            offset = androidx.compose.ui.geometry.Offset.Zero
                            lastInteractionTime = System.currentTimeMillis()
                        },
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.3f), shape = CircleShape)
                    ) {
                        Icon(Icons.Default.ZoomOut, "Reset Zoom", tint = Color.White)
                    }
                }
            }

            // Bottom Controls
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))
                        )
                    )
                    .padding(16.dp)
                    .navigationBarsPadding()
            ) {
                Text(
                    text = video.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                // Redesigned Progress Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatTime(sliderPosition?.toLong() ?: currentPosition, duration),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(45.dp)
                    )
                    
                    Slider(
                        value = sliderPosition ?: currentPosition.toFloat(),
                        onValueChange = { 
                            sliderPosition = it
                            lastInteractionTime = System.currentTimeMillis()
                        },
                        onValueChangeFinished = {
                            sliderPosition?.let {
                                exoPlayer.seekTo(it.toLong())
                                currentPosition = it.toLong()
                            }
                            sliderPosition = null
                            lastInteractionTime = System.currentTimeMillis()
                        },
                        valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                        modifier = Modifier.weight(1f).height(24.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent
                        )
                    )
                    
                    Text(
                        text = formatTime(duration, duration),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(45.dp).padding(start = 4.dp)
                    )
                }
            }
        }
    }
}

fun formatTime(ms: Long, totalMs: Long = 0): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val totalDurationSeconds = (totalMs / 1000).coerceAtLeast(0)
    
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    
    val showHours = hours > 0 || totalDurationSeconds >= 3600
    
    return if (showHours) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
