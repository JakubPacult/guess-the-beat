package com.example.guessthebeat.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.guessthebeat.FriendRequest
import com.example.guessthebeat.PlayerStats
import com.example.guessthebeat.UserProfile
import com.example.guessthebeat.data.firebase.DuelRepository
import com.example.guessthebeat.data.firebase.FriendsRepository
import com.example.guessthebeat.getAvatarDrawableRes
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.launch

@Composable
fun FriendsScreen(
    currentUid: String?,
    userProfile: UserProfile?,
    onNavigateToMap: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val friendsRepository = remember { FriendsRepository() }
    val duelRepository = remember { DuelRepository() }

    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    var friendsStats by remember { mutableStateOf<List<PlayerStats>>(emptyList()) }
    var friendRecords by remember { mutableStateOf<Map<String, Pair<Int, Int>>>(emptyMap()) }
    var incomingRequests by remember { mutableStateOf<List<FriendRequest>>(emptyList()) }
    var sentRequests by remember { mutableStateOf<List<FriendRequest>>(emptyList()) }

    suspend fun reloadData() {
        val uid = currentUid ?: return
        isLoading = true
        val acceptedUids = friendsRepository.getAcceptedFriendUids(uid)
        friendsStats = friendsRepository.getUsersStats(acceptedUids)
        incomingRequests = friendsRepository.getIncomingRequests(uid)
        sentRequests = friendsRepository.getSentRequests(uid)
        if (acceptedUids.isNotEmpty()) {
            friendRecords = duelRepository.getFriendMatchRecords(uid, acceptedUids)
        }
        isLoading = false
    }

    LaunchedEffect(currentUid) {
        if (currentUid != null) {
            reloadData()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Znajomi i Zaproszenia",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 48.dp)
            )

            IconButton(
                onClick = {
                    scope.launch {
                        reloadData()
                    }
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Odśwież",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Pole wyszukiwania i wysyłania zaproszenia
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Wpisz nick lub UID znajomego") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = {
                val uid = currentUid ?: return@Button
                val nick = userProfile?.nickname ?: "Gracz"
                if (searchQuery.isBlank()) return@Button
                scope.launch {
                    isLoading = true
                    errorMessage = null
                    successMessage = null
                    friendsRepository.sendFriendRequest(uid, nick, searchQuery)
                        .onSuccess { msg ->
                            successMessage = msg
                            searchQuery = ""
                            sentRequests = friendsRepository.getSentRequests(uid)
                        }
                        .onFailure { e ->
                            errorMessage = e.localizedMessage ?: "Nie udało się wysłać zaproszenia"
                        }
                    isLoading = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            enabled = searchQuery.isNotBlank() && !isLoading
        ) {
            Icon(Icons.Default.PersonAdd, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Wyślij zaproszenie")
        }

        val err = errorMessage
        if (err != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(err, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
        }

        val succ = successMessage
        if (succ != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(succ, color = Color(0xFF00E676), fontSize = 14.sp)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Zarządzanie znajomymi",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            TextButton(onClick = onNavigateToMap) {
                Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Mapa stref")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // SEKCJA 1: OTRZYMANE ZAPROSZENIA
                if (incomingRequests.isNotEmpty()) {
                    item {
                        Text(
                            text = "📥 Otrzymane zaproszenia (${incomingRequests.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    items(incomingRequests) { req ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        modifier = Modifier.size(40.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Image(
                                            painter = painterResource(id = getAvatarDrawableRes(req.senderAvatarId)),
                                            contentDescription = "Awatar",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = req.senderNickname,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Chce zostać Twoim znajomym",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    IconButton(
                                        onClick = {
                                            val uid = currentUid ?: return@IconButton
                                            scope.launch {
                                                isLoading = true
                                                friendsRepository.acceptRequest(req)
                                                incomingRequests = friendsRepository.getIncomingRequests(uid)
                                                val fUids = userProfile?.friendUids ?: emptyList()
                                                friendsStats = friendsRepository.getUsersStats(fUids + req.senderUid)
                                                isLoading = false
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = "Zaakceptuj", tint = Color(0xFF00E676))
                                    }
                                    IconButton(
                                        onClick = {
                                            val uid = currentUid ?: return@IconButton
                                            scope.launch {
                                                isLoading = true
                                                friendsRepository.rejectRequest(req.id)
                                                incomingRequests = friendsRepository.getIncomingRequests(uid)
                                                isLoading = false
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Odrzuć", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }

                // SEKCJA 2: WYSŁANE ZAPROSZENIA
                if (sentRequests.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Wysłane zaproszenia (${sentRequests.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    items(sentRequests) { req ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        modifier = Modifier.size(40.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = req.receiverNickname.take(1).uppercase(),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 18.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = req.receiverNickname,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Oczekiwanie na akceptację...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                TextButton(
                                    onClick = {
                                        val uid = currentUid ?: return@TextButton
                                        scope.launch {
                                            isLoading = true
                                            friendsRepository.cancelSentRequest(req.id)
                                            sentRequests = friendsRepository.getSentRequests(uid)
                                            isLoading = false
                                        }
                                    }
                                ) {
                                    Text("Cofnij", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                // SEKCJA 3: ZAAKCEPTOWANI ZNAJOMI
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Twoi znajomi (${friendsStats.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (friendsStats.isEmpty()) {
                    item {
                        Text(
                            text = "Brak znajomych. Wpisz wyżej nick lub UID i wyślij zaproszenie!",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    items(friendsStats) { friend ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        modifier = Modifier.size(48.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                       Image(
                                           painter = painterResource(id = getAvatarDrawableRes(friend.avatarId)),
                                           contentDescription = "Awatar",
                                           contentScale = ContentScale.Crop,
                                           modifier = Modifier.fillMaxSize()
                                       )
                                    }

                                    Column {
                                        Text(
                                            text = friend.nickname,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.EmojiEvents,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Rekord: ${friend.bestScore} pkt",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (friend.highScoreLocationName != null) {
                                            Text(
                                                text = "Strefa: ${friend.highScoreLocationName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        val rec = friendRecords[friend.uid] ?: (0 to 0)
                                        Text(
                                            text = "Bilans gier: 🏆 ${rec.first} W  •  ❌ ${rec.second} P",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        val uid = currentUid ?: return@IconButton
                                        scope.launch {
                                            isLoading = true
                                            friendsRepository.removeFriend(uid, friend.uid)
                                            friendsStats = friendsStats.filter { it.uid != friend.uid }
                                            isLoading = false
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Usuń znajomego",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
