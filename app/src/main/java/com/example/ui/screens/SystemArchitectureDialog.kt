package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemArchitectureDialog(
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxHeight(0.9f),
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Terminal, contentDescription = null, tint = EmeraldPrimary)
                    Text("System Blueprint & Code Architecture", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }
        },
        text = {
            Column {
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 0.dp
                ) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                        Text("Architecture Diagram", modifier = Modifier.padding(12.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) {
                        Text("Database Schemas", modifier = Modifier.padding(12.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }) {
                        Text("Node.js WebSocket + Redis", modifier = Modifier.padding(12.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }) {
                        Text("Agora WebRTC Setup", modifier = Modifier.padding(12.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    when (selectedTab) {
                        0 -> ArchitectureDiagramContent()
                        1 -> DatabaseSchemasContent()
                        2 -> NodeJsWebSocketSnippetContent()
                        3 -> AgoraWebRtcSnippetContent()
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Close Blueprint")
            }
        }
    )
}

@Composable
fun ArchitectureDiagramContent() {
    val text = """
    ┌────────────────────────────────────────────────────────────────────────┐
    │                      LITPRO HYBRID ARCHITECTURE                        │
    └────────────────────────────────────────────────────────────────────────┘

    [Flutter / Jetpack Compose Android Client]
       │
       ├──► HTTPS REST API ────► [Node.js / Express Gateway API]
       │                            │
       │                            ├──► [PostgreSQL] (Users, Profiles, KYC, Posts)
       │                            └──► [AWS S3 / Cloudflare R2] (Media & Documents)
       │
       ├──► WebSockets ─────────► [Node.js WSS / Redis PubSub]
       │                            │
       │                            └──► [Redis Cluster] (24h Ephemeral Messages TTL)
       │
       └──► WebRTC / Voice ─────► [LiveKit / Agora RTC Engine] (Voice Pitch Rooms)
    """

    CodeSnippetBox(code = text)
}

@Composable
fun DatabaseSchemasContent() {
    val schemaCode = """
    // PostgreSQL / Prisma Schema
    model User {
      id                 String      @id @default(uuid())
      email              String      @unique
      accountType        AccountType @default(STANDARD) // STANDARD, BUSINESS, INVESTOR
      verificationStatus KycStatus   @default(UNVERIFIED)
      wilaya             String?     // e.g., "16 - Algiers", "31 - Oran"
      companyName        String?
      createdAt          DateTime    @default(now())
      posts              Post[]
      kycSubmissions     Kyc[]
    }

    // Redis Key Structure for 24h Ephemeral Direct Messaging
    // Key: "chat:msg:{messageId}"
    // EXPIRE: 86400 seconds (24 hours)
    """

    CodeSnippetBox(code = schemaCode)
}

@Composable
fun NodeJsWebSocketSnippetContent() {
    val code = """
    // Node.js + WebSocket + Redis Ephemeral Message Handler (24h TTL)
    import { WebSocketServer } from 'ws';
    import { createClient } from 'redis';

    const redis = createClient({ url: process.env.REDIS_URL });
    await redis.connect();

    const wss = new WebSocketServer({ port: 8080 });

    wss.on('connection', (ws, req) => {
      ws.on('message', async (data) => {
        const msg = JSON.parse(data.toString());
        
        if (msg.type === 'SEND_EPHEMERAL_MESSAGE') {
          const messageKey = `chat:msg:` + msg.messageId;
          const ttlSeconds = (msg.ttlHours || 24) * 3600;

          // Store in Redis with EXPIRE (Self-destruct TTL)
          await redis.set(messageKey, JSON.stringify(msg), { EX: ttlSeconds });

          // Publish via Redis PubSub to recipient socket
          await redis.publish(`channel:` + msg.receiverId, JSON.stringify(msg));
        }
      });
    });
    """

    CodeSnippetBox(code = code)
}

@Composable
fun AgoraWebRtcSnippetContent() {
    val code = """
    // Agora RTC Token Generator Node.js Service for Investor Voice Rooms
    import { RtcTokenBuilder, RtcRole } from 'agora-access-token';

    export function generateVoiceRoomToken(channelName, uid, role) {
      const appId = process.env.AGORA_APP_ID;
      const appCertificate = process.env.AGORA_APP_CERTIFICATE;
      const rtcRole = role === 'SPEAKER' ? RtcRole.PUBLISHER : RtcRole.SUBSCRIBER;
      const expirationTimeInSeconds = 3600 * 4; // 4h pitch duration limit
      const currentTimestamp = Math.floor(Date.now() / 1000);
      const privilegeExpiredTs = currentTimestamp + expirationTimeInSeconds;

      return RtcTokenBuilder.buildTokenWithUid(
        appId, appCertificate, channelName, uid, rtcRole, privilegeExpiredTs
      );
    }
    """

    CodeSnippetBox(code = code)
}

@Composable
fun CodeSnippetBox(code: String) {
    Surface(
        color = Color(0xFF0F172A),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = code.trimIndent(),
            modifier = Modifier.padding(12.dp),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = Color(0xFF38BDF8),
            lineHeight = 15.sp
        )
    }
}
