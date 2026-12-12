package jp.techacademy.vuthi.thu.autoslideshowapp

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        this.setContent {
            MaterialTheme {
                AutoSlideShowScreen(lifecycle)
            }
        }
    }
}

@Composable
fun AutoSlideShowScreen(lifecycle: Lifecycle) {

    val context = LocalContext.current

    // 画像URIのリスト
    val imageUriList = remember {
        mutableStateListOf<Uri>()
    }

    // 現在表示している画像の位置
    var currentIndex by remember {
        mutableStateOf(0)
    }

    // 再生・停止状態
    var isPlaying by remember {
        mutableStateOf(false)
    }

    // パーミッションの状態
    var hasPermission by remember {
        mutableStateOf(hasImagePermission(context))
    }

    var fullAccess by remember {
        mutableStateOf(hasFullImagePermission(context))
    }

    var refreshCount by remember {
        mutableStateOf(0)
    }

    // パーミッション要求
    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            refreshCount++
        }

    // 初回起動時にパーミッションを確認
    LaunchedEffect(Unit) {
        if (!hasImagePermission(context)) {
            permissionLauncher.launch(imagePermissions())
        }
    }

    // アプリに戻った際に権限を再確認
    // バックグラウンドに移動したら再生停止
    DisposableEffect(lifecycle) {

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> refreshCount++
                Lifecycle.Event.ON_STOP -> isPlaying = false
                else -> Unit
            }
        }

        lifecycle.addObserver(observer)

        onDispose {
            lifecycle.removeObserver(observer)
        }
    }

    // 権限確認後、画像一覧を取得
    LaunchedEffect(refreshCount) {

        isPlaying = false

        hasPermission = hasImagePermission(context)
        fullAccess = hasFullImagePermission(context)

        val images = if (hasPermission) {
            withContext(Dispatchers.IO) {
                getImageUris(context)
            }
        } else {
            emptyList()
        }

        imageUriList.clear()
        imageUriList.addAll(images)

        currentIndex = 0
    }

    // 2秒間隔の自動送り処理
    LaunchedEffect(isPlaying) {

        while (isPlaying) {

            delay(2000L)

            if (isPlaying && imageUriList.isNotEmpty()) {

                currentIndex =
                    (currentIndex + 1) % imageUriList.size
            }
        }
    }

    // 画像の有無を確認
    val hasImages = imageUriList.isNotEmpty()

    val currentUri = imageUriList.getOrNull(currentIndex)

    // 画面レイアウト
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        Text(
            text = "Auto Slide Show",
            style = MaterialTheme.typography.headlineMedium
        )

        // 画像表示エリア
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {

            // ImageViewをCompose内で使用
            AndroidView(
                factory = { viewContext ->
                    ImageView(viewContext).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        contentDescription = "スライド画像"
                    }
                },
                update = { imageView ->

                    if (imageView.tag != currentUri) {
                        imageView.setImageDrawable(null)

                        try {
                            imageView.setImageURI(currentUri)
                            imageView.tag = currentUri
                        } catch (e: SecurityException) {
                            imageView.setImageDrawable(null)
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // パーミッション拒否・画像なしの場合
            if (!hasImages) {

                Text(
                    text = if (!hasPermission) {
                        "画像へのアクセスを許可してください"
                    } else {
                        "端末に画像がありません"
                    }
                )
            }
        }

        // 現在の画像番号
        Text(
            text = if (hasImages) {
                "${currentIndex + 1} / ${imageUriList.size}"
            } else {
                "0 / 0"
            }
        )

        // 3つの操作ボタン
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            // 戻るボタン
            Button(
                onClick = {
                    if (imageUriList.isNotEmpty()) {
                        currentIndex =
                            (currentIndex - 1 + imageUriList.size) %
                                    imageUriList.size
                    }
                },
                enabled = hasImages && !isPlaying,
                modifier = Modifier.weight(1f)
            ) {
                Text("戻る")
            }

            // 再生・停止ボタン
            Button(
                onClick = {
                    isPlaying = !isPlaying
                },
                enabled = hasImages,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    if (isPlaying) "停止" else "再生"
                )
            }

            // 進むボタン
            Button(
                onClick = {
                    if (imageUriList.isNotEmpty()) {
                        currentIndex =
                            (currentIndex + 1) % imageUriList.size
                    }
                },
                enabled = hasImages && !isPlaying,
                modifier = Modifier.weight(1f)
            ) {
                Text("進む")
            }
        }

        // 権限がない場合、または部分アクセスの場合
        if (!hasPermission || !fullAccess) {
            OutlinedButton(
                onClick = {
                    isPlaying = false
                    permissionLauncher.launch(imagePermissions())
                }
            ) {
                Text(
                    if (hasPermission) {
                        "アクセスする画像を変更"
                    } else {
                        "画像アクセスを許可"
                    }
                )
            }
        }

        Text(
            text = if (isPlaying) {
                "スライドショー再生中"
            } else {
                "2秒間隔のスライドショー"
            },
            style = MaterialTheme.typography.bodySmall
        )
    }
}

// Androidバージョンに応じたパーミッション
private fun imagePermissions(): Array<String> {

    return when {

        Build.VERSION.SDK_INT >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )

        Build.VERSION.SDK_INT >= 33 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES
        )

        else -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE
        )
    }
}

// 全画像へのアクセス権限を確認
private fun hasFullImagePermission(context: Context): Boolean {

    val permission =
        if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    return ContextCompat.checkSelfPermission(
        context, permission
    ) == PackageManager.PERMISSION_GRANTED
}

// 全画像または選択画像へのアクセス権限を確認
private fun hasImagePermission(context: Context): Boolean {

    return hasFullImagePermission(context) ||
            (
                    Build.VERSION.SDK_INT >= 34 &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                            ) == PackageManager.PERMISSION_GRANTED
                    )
}

// ContentProviderを利用してGallery画像のURIを取得
private fun getImageUris(context: Context): List<Uri> {

    val imageList = mutableListOf<Uri>()

    val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    val projection = arrayOf(
        MediaStore.Images.Media._ID
    )

    val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} ASC"

    try {

        context.contentResolver.query(
            uri,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->

            val idColumn = cursor.getColumnIndexOrThrow(
                MediaStore.Images.Media._ID
            )

            while (cursor.moveToNext()) {

                val id = cursor.getLong(idColumn)

                val imageUri = ContentUris.withAppendedId(
                    uri, id
                )

                imageList.add(imageUri)
            }
        }

    } catch (e: SecurityException) {
        imageList.clear()
    }

    return imageList
}