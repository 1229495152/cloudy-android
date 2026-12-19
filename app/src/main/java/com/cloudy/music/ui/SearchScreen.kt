package com.cloudy.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudy.music.Corners
import com.cloudy.music.LocalCloudyPalette
import com.cloudy.music.NetEase
import com.cloudy.music.Player
import com.cloudy.music.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SearchScreen() {
    val p = LocalCloudyPalette.current
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun doSearch(text: String = q) {
        if (text.isBlank()) return
        loading = true; err = null
        scope.launch {
            try { results = withContext(Dispatchers.IO) { NetEase.search(text) } }
            catch (e: Exception) { err = e.message; results = emptyList() }
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().padding(top = 44.dp, bottom = 80.dp, start = 16.dp, end = 16.dp)) {
        Label("搜索", 30, FontWeight.ExtraBold)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(Corners.capsule.dp)).background(p.pane).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = p.muted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                BasicTextField(
                    value = q, onValueChange = { q = it },
                    textStyle = TextStyle(color = p.text, fontSize = 14.sp),
                    cursorBrush = SolidColor(p.accent),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (q.isEmpty()) Label("搜歌名、歌手、专辑…", 14, color = p.faint)
            }
            PressableCapsule(onClick = { doSearch() }) { Label("搜索", 13, FontWeight.SemiBold) }
        }
        Spacer(Modifier.height(12.dp))
        if (loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.accent) }
        else if (err != null) Label("出错了：$err", 13, color = p.muted)
        else LazyColumn(Modifier.fillMaxSize()) {
            items(results.size) { i ->
                TrackRow(results[i], i, onClick = { Player.setQueue(results, i) })
            }
        }
    }
}
