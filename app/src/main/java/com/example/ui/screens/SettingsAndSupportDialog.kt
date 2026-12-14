package com.example.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.entities.UserProfileEntity
import com.example.data.local.entities.VoiceRoomEntity
import com.example.data.local.entities.WholesaleProductEntity
import com.example.data.model.ProfileMode
import com.example.data.model.TransportAccount
import com.example.data.model.TransportRide

@Composable
fun SettingsAndSupportDialog(
    onDismiss: () -> Unit,
    currentUser: UserProfileEntity? = null,
    activeProfileMode: ProfileMode = ProfileMode.SOCIAL,
    onSwitchProfileMode: (ProfileMode) -> Unit = {},
    wholesaleProducts: List<WholesaleProductEntity> = emptyList(),
    onContactSeller: (UserProfileEntity) -> Unit = {},
    onRequestWholesaleActivation: (storeName: String, licenseNumber: String, phone: String, wilaya: String, onDone: (Result<UserProfileEntity>) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onPublishWholesaleProduct: (WholesaleProductEntity, onDone: (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    onDeleteWholesaleProduct: (String) -> Unit = {},
    onToggleSaveProduct: (productId: String, currentSaved: Boolean) -> Unit = { _, _ -> },
    onOpenKycVerification: () -> Unit = {},
    voiceRooms: List<VoiceRoomEntity> = emptyList(),
    onJoinPitchRoom: (VoiceRoomEntity) -> Unit = {},
    onOpenArchitectureBlueprint: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onOpenStore: () -> Unit = {},
    onOpenTransport: () -> Unit = {},
    onOpenPremium: () -> Unit = {},
    onOpenAdminModeration: () -> Unit = {},
    isAdmin: Boolean = false,
    transportAccounts: List<TransportAccount> = emptyList(),
    myTransportAccount: TransportAccount? = null,
    myTransportRides: List<TransportRide> = emptyList(),
    openTransportRides: List<TransportRide> = emptyList(),
    onSaveTransportAccount: (TransportAccount, onDone: (Result<TransportAccount>) -> Unit) -> Unit = { _, onDone -> onDone(Result.failure(IllegalStateException("Unavailable"))) },
    onToggleDriverOnline: (Boolean, onDone: (Result<Unit>) -> Unit) -> Unit = { _, onDone -> onDone(Result.success(Unit)) },
    onRequestTransportRide: (TransportRide, onDone: (Result<TransportRide>) -> Unit) -> Unit = { _, onDone -> onDone(Result.failure(IllegalStateException("Unavailable"))) },
    onAcceptTransportRide: (TransportRide, onDone: (Result<Unit>) -> Unit) -> Unit = { _, onDone -> onDone(Result.success(Unit)) },
    onUpdateTransportRideStatus: (TransportRide, String, onDone: (Result<Unit>) -> Unit) -> Unit = { _, _, onDone -> onDone(Result.success(Unit)) },
    onOpenRideRequest: () -> Unit = {},
    onOpenDriverDashboard: () -> Unit = {}
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize()
        ) {
            SettingsScreen(
                onNavigateBack = onDismiss,
                currentUser = currentUser,
                activeProfileMode = activeProfileMode,
                onSwitchProfileMode = onSwitchProfileMode,
                wholesaleProducts = wholesaleProducts,
                onContactSeller = onContactSeller,
                onRequestWholesaleActivation = onRequestWholesaleActivation,
                onPublishWholesaleProduct = onPublishWholesaleProduct,
                onDeleteWholesaleProduct = onDeleteWholesaleProduct,
                onToggleSaveProduct = onToggleSaveProduct,
                onOpenKycVerification = onOpenKycVerification,
                voiceRooms = voiceRooms,
                onJoinPitchRoom = onJoinPitchRoom,
                onOpenArchitectureBlueprint = onOpenArchitectureBlueprint,
                onSignOut = {
                    onDismiss()
                    onSignOut()
                },
                onOpenStore = onOpenStore,
                onOpenTransport = onOpenTransport,
                onOpenPremium = onOpenPremium,
                onOpenAdminModeration = onOpenAdminModeration,
                isAdmin = isAdmin,
                transportAccounts = transportAccounts,
                myTransportAccount = myTransportAccount,
                myTransportRides = myTransportRides,
                openTransportRides = openTransportRides,
                onSaveTransportAccount = onSaveTransportAccount,
                onToggleDriverOnline = onToggleDriverOnline,
                onRequestTransportRide = onRequestTransportRide,
                onAcceptTransportRide = onAcceptTransportRide,
                onUpdateTransportRideStatus = onUpdateTransportRideStatus,
                onOpenRideRequest = onOpenRideRequest,
                onOpenDriverDashboard = onOpenDriverDashboard
            )
        }
    }
}
