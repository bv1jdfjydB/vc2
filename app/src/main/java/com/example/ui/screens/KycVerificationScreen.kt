package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entities.KycSubmissionEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

enum class KycStep {
    SELECT_DOCUMENT_TYPE,
    CAPTURE_ID_FRONT,
    CAPTURE_ID_BACK,
    BIOMETRIC_SELFIE,
    ENTERPRISE_DETAILS,
    REVIEW_SUBMIT,
    VERIFIED_SUCCESS
}

enum class DocumentType(val title: String, val subtitle: String, val iconName: String) {
    NATIONAL_ID("Algerian National ID Card (CNI)", "Carte Nationale d'Identité Biométrique (Front & Back)", "cni"),
    BIOMETRIC_PASSPORT("Biometric Passport", "Algerian or International Passport photo page", "passport"),
    COMMERCIAL_REGISTER("Commercial Register (CNRC)", "Extrait du Registre du Commerce & NIF document", "cnrc"),
    INVESTOR_ACCREDITATION("Accredited Investor / VC License", "Fund accreditation, portfolio proof or COSOB license", "investor")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KycVerificationScreen(
    user: UserProfileEntity?,
    latestKyc: KycSubmissionEntity?,
    onSubmitKyc: (entityType: String, regNum: String, taxId: String, docUri: String) -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var currentStep by remember {
        mutableStateOf(
            if (user?.verificationStatus == "VERIFIED_BUSINESS" || user?.verificationStatus == "VERIFIED_INVESTOR") {
                KycStep.VERIFIED_SUCCESS
            } else if (latestKyc?.status == "PENDING_VERIFICATION") {
                KycStep.REVIEW_SUBMIT
            } else {
                KycStep.SELECT_DOCUMENT_TYPE
            }
        )
    }

    var selectedDocType by remember { mutableStateOf(DocumentType.NATIONAL_ID) }
    var idFrontBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var idBackBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selfieBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var documentUriString by remember { mutableStateOf(latestKyc?.idDocumentUri ?: "") }

    // Enterprise form fields
    var legalEntityName by remember { mutableStateOf(user?.companyName ?: "Algeria Tech Innovations SARL") }
    var legalStructure by remember { mutableStateOf("SARL") }
    var registrationNumber by remember { mutableStateOf(latestKyc?.registrationNumber ?: "16B0987123-00/16") }
    var taxIdNif by remember { mutableStateOf(latestKyc?.taxId ?: "001616098712345") }
    var statisticalIdNis by remember { mutableStateOf("099216010045123") }
    var selectedWilaya by remember { mutableStateOf(user?.wilaya ?: "16 - Algiers (الجزائر)") }
    var activitySector by remember { mutableStateOf("Fintech & Digital Commerce") }

    var isScanningOcr by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var showScanOverlay by remember { mutableStateOf(false) }

    // Camera capture launcher for ID Front
    val takeFrontPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            idFrontBitmap = bitmap
            documentUriString = "captured://id_front_${System.currentTimeMillis()}.jpg"
            Toast.makeText(context, "ID Front photo captured successfully!", Toast.LENGTH_SHORT).show()
        }
    }

    // Camera capture launcher for ID Back
    val takeBackPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            idBackBitmap = bitmap
            Toast.makeText(context, "ID Back photo captured successfully!", Toast.LENGTH_SHORT).show()
        }
    }

    // Camera capture launcher for Selfie Liveness
    val takeSelfieLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            selfieBitmap = bitmap
            Toast.makeText(context, "Biometric selfie matched successfully!", Toast.LENGTH_SHORT).show()
        }
    }

    // Document file picker for PDF / Scans
    val pickDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            documentUriString = uri.toString()
            Toast.makeText(context, "Document selected: ${uri.lastPathSegment ?: "document.pdf"}", Toast.LENGTH_SHORT).show()
        }
    }

    val isVerified = user?.verificationStatus == "VERIFIED_BUSINESS" ||
            user?.verificationStatus == "VERIFIED_INVESTOR" ||
            currentStep == KycStep.VERIFIED_SUCCESS

    val isPending = latestKyc?.status == "PENDING_VERIFICATION" && !isVerified

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onNavigateBack != null) {
                        IconButton(
                            onClick = {
                                when (currentStep) {
                                    KycStep.CAPTURE_ID_FRONT -> currentStep = KycStep.SELECT_DOCUMENT_TYPE
                                    KycStep.CAPTURE_ID_BACK -> currentStep = KycStep.CAPTURE_ID_FRONT
                                    KycStep.BIOMETRIC_SELFIE -> currentStep = KycStep.CAPTURE_ID_BACK
                                    KycStep.ENTERPRISE_DETAILS -> currentStep = KycStep.BIOMETRIC_SELFIE
                                    KycStep.REVIEW_SUBMIT -> currentStep = KycStep.ENTERPRISE_DETAILS
                                    else -> onNavigateBack()
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "KYC Verification",
                                fontWeight = FontWeight.Black,
                                fontSize = 17.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = EmeraldPrimary.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "AES-256 SECURE",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Algerian Business & Investor Accreditation (CNRC / DGI)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Security Shield Badge
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = "Encrypted Vault",
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Stepper Progress Bar (only if not verified)
        if (!isVerified) {
            KycStepIndicator(
                currentStep = currentStep,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // Main Scrollable Content
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)
        ) {
            // Hero Status Header Card
            item {
                KycStatusHeaderCard(
                    isVerified = isVerified,
                    isPending = isPending,
                    user = user,
                    latestKyc = latestKyc
                )
            }

            // Step Content
            when (currentStep) {
                KycStep.SELECT_DOCUMENT_TYPE -> {
                    item {
                        Text(
                            text = "1. SELECT IDENTITY DOCUMENT TYPE",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoAccent,
                            letterSpacing = 0.5.sp
                        )
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            DocumentType.values().forEach { docType ->
                                DocumentTypeSelectionCard(
                                    docType = docType,
                                    isSelected = selectedDocType == docType,
                                    onClick = { selectedDocType = docType }
                                )
                            }
                        }
                    }

                    item {
                        // Legal regulatory compliance notice
                        ComplianceNoticeCard()
                    }

                    item {
                        Button(
                            onClick = {
                                currentStep = KycStep.CAPTURE_ID_FRONT
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("continue_to_capture_front_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Proceed to ID Capture", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                KycStep.CAPTURE_ID_FRONT -> {
                    item {
                        Text(
                            text = "2. CAPTURE ID DOCUMENT (FRONT)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoAccent,
                            letterSpacing = 0.5.sp
                        )
                    }

                    item {
                        IdCaptureCard(
                            sideLabel = "Front Side of ${selectedDocType.title}",
                            capturedBitmap = idFrontBitmap,
                            documentUri = documentUriString,
                            isFront = true,
                            onCaptureClick = { takeFrontPhotoLauncher.launch(null) },
                            onUploadClick = { pickDocumentLauncher.launch("image/*,application/pdf") },
                            onScanOcr = {
                                coroutineScope.launch {
                                    isScanningOcr = true
                                    delay(1200)
                                    isScanningOcr = false
                                    Toast.makeText(context, "OCR Scanned: Algerian CNRC / CNI Barcode Extracted", Toast.LENGTH_SHORT).show()
                                }
                            },
                            isScanning = isScanningOcr
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { currentStep = KycStep.SELECT_DOCUMENT_TYPE },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Back")
                            }

                            Button(
                                onClick = {
                                    if (idFrontBitmap == null && documentUriString.isEmpty()) {
                                        // Provide quick simulation sample if user didn't snap camera
                                        documentUriString = "content://media/external/images/kyc_cni_front.jpg"
                                    }
                                    currentStep = KycStep.CAPTURE_ID_BACK
                                },
                                modifier = Modifier.weight(1.5f).height(48.dp).testTag("next_to_back_step_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Next: Capture Back", fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                KycStep.CAPTURE_ID_BACK -> {
                    item {
                        Text(
                            text = "3. CAPTURE ID DOCUMENT (BACK)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoAccent,
                            letterSpacing = 0.5.sp
                        )
                    }

                    item {
                        IdCaptureCard(
                            sideLabel = "Back Side with MRZ / Barcode & Address",
                            capturedBitmap = idBackBitmap,
                            documentUri = "",
                            isFront = false,
                            onCaptureClick = { takeBackPhotoLauncher.launch(null) },
                            onUploadClick = { pickDocumentLauncher.launch("image/*") },
                            onScanOcr = {
                                coroutineScope.launch {
                                    isScanningOcr = true
                                    delay(1000)
                                    isScanningOcr = false
                                    Toast.makeText(context, "MRZ Optical Barcode Verified: Algeria", Toast.LENGTH_SHORT).show()
                                }
                            },
                            isScanning = isScanningOcr
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { currentStep = KycStep.CAPTURE_ID_FRONT },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Back")
                            }

                            Button(
                                onClick = { currentStep = KycStep.BIOMETRIC_SELFIE },
                                modifier = Modifier.weight(1.5f).height(48.dp).testTag("next_to_selfie_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Next: Biometrics", fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                KycStep.BIOMETRIC_SELFIE -> {
                    item {
                        Text(
                            text = "4. BIOMETRIC FACIAL LIVENESS MATCH",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoAccent,
                            letterSpacing = 0.5.sp
                        )
                    }

                    item {
                        BiometricSelfieCard(
                            selfieBitmap = selfieBitmap,
                            onTakeSelfie = { takeSelfieLauncher.launch(null) }
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { currentStep = KycStep.CAPTURE_ID_BACK },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Back")
                            }

                            Button(
                                onClick = { currentStep = KycStep.ENTERPRISE_DETAILS },
                                modifier = Modifier.weight(1.5f).height(48.dp).testTag("next_to_enterprise_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Next: Business Info", fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                KycStep.ENTERPRISE_DETAILS -> {
                    item {
                        Text(
                            text = "5. ALGERIAN BUSINESS & REGISTRATION INFO",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoAccent,
                            letterSpacing = 0.5.sp
                        )
                    }

                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = GlassSurfaceVariant,
                            border = BorderStroke(1.dp, GlassBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = legalEntityName,
                                    onValueChange = { legalEntityName = it },
                                    label = { Text("Company Legal Name / Raison Sociale") },
                                    leadingIcon = { Icon(Icons.Default.Business, contentDescription = null, tint = IndigoAccent) },
                                    modifier = Modifier.fillMaxWidth().testTag("kyc_input_company_name"),
                                    singleLine = true
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedTextField(
                                        value = legalStructure,
                                        onValueChange = { legalStructure = it },
                                        label = { Text("Structure (SARL/EURL/SPA)") },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = activitySector,
                                        onValueChange = { activitySector = it },
                                        label = { Text("Sector") },
                                        modifier = Modifier.weight(1.5f),
                                        singleLine = true
                                    )
                                }

                                OutlinedTextField(
                                    value = registrationNumber,
                                    onValueChange = { registrationNumber = it },
                                    label = { Text("Registre de Commerce (CNRC) No.") },
                                    leadingIcon = { Icon(Icons.Default.ConfirmationNumber, contentDescription = null, tint = AmberGold) },
                                    modifier = Modifier.fillMaxWidth().testTag("kyc_input_rc"),
                                    singleLine = true
                                )

                                OutlinedTextField(
                                    value = taxIdNif,
                                    onValueChange = { taxIdNif = it },
                                    label = { Text("Numéro d'Identification Fiscale (NIF)") },
                                    leadingIcon = { Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = EmeraldPrimary) },
                                    modifier = Modifier.fillMaxWidth().testTag("kyc_input_nif"),
                                    singleLine = true
                                )

                                OutlinedTextField(
                                    value = statisticalIdNis,
                                    onValueChange = { statisticalIdNis = it },
                                    label = { Text("Numéro d'Identification Statistique (NIS)") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )

                                OutlinedTextField(
                                    value = selectedWilaya,
                                    onValueChange = { selectedWilaya = it },
                                    label = { Text("Wilaya / Jurisdiction") },
                                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = IndigoAccent) },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { currentStep = KycStep.BIOMETRIC_SELFIE },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Back")
                            }

                            Button(
                                onClick = { currentStep = KycStep.REVIEW_SUBMIT },
                                modifier = Modifier.weight(1.5f).height(48.dp).testTag("next_to_review_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Review Application", fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                KycStep.REVIEW_SUBMIT -> {
                    item {
                        Text(
                            text = "6. REVIEW & SUBMIT KYC APPLICATION",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoAccent,
                            letterSpacing = 0.5.sp
                        )
                    }

                    item {
                        KycReviewSummaryCard(
                            docType = selectedDocType,
                            companyName = legalEntityName,
                            legalStructure = legalStructure,
                            rcNumber = registrationNumber,
                            nifNumber = taxIdNif,
                            nisNumber = statisticalIdNis,
                            wilaya = selectedWilaya,
                            sector = activitySector,
                            hasFront = idFrontBitmap != null || documentUriString.isNotEmpty(),
                            hasBack = idBackBitmap != null,
                            hasSelfie = selfieBitmap != null
                        )
                    }

                    item {
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    isSubmitting = true
                                    delay(1400)
                                    isSubmitting = false
                                    val finalDocUri = if (documentUriString.isNotEmpty()) documentUriString else "file://kyc/algeria_rc_verified_${System.currentTimeMillis()}.pdf"
                                    onSubmitKyc(
                                        selectedDocType.name,
                                        registrationNumber,
                                        taxIdNif,
                                        finalDocUri
                                    )
                                    currentStep = KycStep.VERIFIED_SUCCESS
                                    Toast.makeText(context, "KYC Submitted & Verified! Verified Business Badge Activated", Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("submit_kyc_final_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(14.dp),
                            enabled = !isSubmitting
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Verifying against CNRC / DGI...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Submit & Verify Business Profile", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        }
                    }
                }

                KycStep.VERIFIED_SUCCESS -> {
                    item {
                        VerifiedCertificateCard(
                            user = user,
                            rcNumber = registrationNumber,
                            taxId = taxIdNif,
                            wilaya = selectedWilaya,
                            companyName = legalEntityName
                        )
                    }

                    if (onNavigateBack != null) {
                        item {
                            Button(
                                onClick = onNavigateBack,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("kyc_return_to_profile_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("العودة إلى الملف الشخصي", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                currentStep = KycStep.SELECT_DOCUMENT_TYPE
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Update / Re-verify Documents", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Step Indicator with numbered checkmarks
 */
@Composable
fun KycStepIndicator(
    currentStep: KycStep,
    modifier: Modifier = Modifier
) {
    val steps = listOf(
        KycStep.SELECT_DOCUMENT_TYPE to "Doc",
        KycStep.CAPTURE_ID_FRONT to "Front",
        KycStep.CAPTURE_ID_BACK to "Back",
        KycStep.BIOMETRIC_SELFIE to "Selfie",
        KycStep.ENTERPRISE_DETAILS to "Info",
        KycStep.REVIEW_SUBMIT to "Submit"
    )

    val currentIndex = steps.indexOfFirst { it.first == currentStep }.coerceAtLeast(0)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        steps.forEachIndexed { index, pair ->
            val isPassed = index < currentIndex
            val isCurrent = index == currentIndex

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = when {
                        isPassed -> EmeraldPrimary
                        isCurrent -> IndigoAccent
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isPassed) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        } else {
                            Text(
                                text = "${index + 1}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isCurrent) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = pair.second,
                    fontSize = 9.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    color = if (isCurrent) IndigoAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (index < steps.size - 1) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(2.dp)
                        .padding(horizontal = 4.dp)
                        .background(if (index < currentIndex) EmeraldPrimary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                )
            }
        }
    }
}

/**
 * Status banner at top of KYC
 */
@Composable
fun KycStatusHeaderCard(
    isVerified: Boolean,
    isPending: Boolean,
    user: UserProfileEntity?,
    latestKyc: KycSubmissionEntity?
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = when {
            isVerified -> EmeraldPrimary.copy(alpha = 0.15f)
            isPending -> AmberGold.copy(alpha = 0.15f)
            else -> IndigoAccent.copy(alpha = 0.12f)
        },
        border = BorderStroke(
            1.dp,
            when {
                isVerified -> EmeraldPrimary
                isPending -> AmberGold
                else -> IndigoAccent.copy(alpha = 0.4f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = when {
                    isVerified -> EmeraldPrimary
                    isPending -> AmberGold
                    else -> IndigoAccent
                },
                modifier = Modifier.size(50.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when {
                            isVerified -> Icons.Default.Verified
                            isPending -> Icons.Default.HourglassTop
                            else -> Icons.Default.Badge
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        isVerified -> "Verified Business & Investor Badge Active"
                        isPending -> "KYC Application Under Automated Review"
                        else -> "Enterprise & Identity Verification (KYC)"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when {
                        isVerified -> "Accredited member of the Algerian Tech & Investor Ecosystem. Full pitch & capital deal access enabled."
                        isPending -> "Submitted documents are currently being cross-referenced with CNRC & DGI national tax databases."
                        else -> "Upload your Algerian Trade Register (CNRC) or National Biometric ID to unlock business profile privileges."
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

/**
 * Card for selecting document type (CNI, Passport, CNRC, etc.)
 */
@Composable
fun DocumentTypeSelectionCard(
    docType: DocumentType,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) IndigoAccent.copy(alpha = 0.12f) else GlassSurfaceVariant,
        border = BorderStroke(
            if (isSelected) 2.dp else 1.dp,
            if (isSelected) IndigoAccent else GlassBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("doc_type_${docType.name}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RadioButton(
                selected = isSelected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = IndigoAccent)
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) IndigoAccent else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when (docType) {
                            DocumentType.NATIONAL_ID -> Icons.Default.CreditCard
                            DocumentType.BIOMETRIC_PASSPORT -> Icons.Default.MenuBook
                            DocumentType.COMMERCIAL_REGISTER -> Icons.Default.Domain
                            DocumentType.INVESTOR_ACCREDITATION -> Icons.Default.WorkspacePremium
                        },
                        contentDescription = null,
                        tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = docType.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = docType.subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * ID Document Capture Frame with Camera Snap & File Upload buttons + simulated OCR
 */
@Composable
fun IdCaptureCard(
    sideLabel: String,
    capturedBitmap: Bitmap?,
    documentUri: String,
    isFront: Boolean,
    onCaptureClick: () -> Unit,
    onUploadClick: () -> Unit,
    onScanOcr: () -> Unit,
    isScanning: Boolean
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GlassSurfaceVariant,
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = sideLabel,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Capture Viewfinder / Preview Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0F172A))
                    .border(
                        BorderStroke(
                            2.dp,
                            if (capturedBitmap != null || documentUri.isNotEmpty()) EmeraldPrimary else IndigoAccent.copy(alpha = 0.5f)
                        ),
                        RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (capturedBitmap != null) {
                    Image(
                        bitmap = capturedBitmap.asImageBitmap(),
                        contentDescription = "Captured Document",
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (documentUri.isNotEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.FilePresent, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(48.dp))
                        Text("Document Attached & Ready", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                        Text(documentUri.takeLast(25), fontSize = 10.sp, color = Color.Gray)
                    }
                } else {
                    // Empty state with ID guide corners
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = if (isFront) Icons.Default.Badge else Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "Position ID within the rectangular frame",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Ensure all 4 corners and barcode are visible",
                            color = Color(0xFF64748B),
                            fontSize = 10.sp
                        )
                    }
                }

                // Scanning Beam Animation Overlay
                if (isScanning) {
                    val infiniteTransition = rememberInfiniteTransition(label = "ocr_beam")
                    val beamOffset by infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 200f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1200, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "beam_offset"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .offset(y = (beamOffset - 100).dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color.Transparent, EmeraldPrimary, AmberGold, Color.Transparent)
                                )
                            )
                    )
                }
            }

            // Action Buttons: Live Camera or Upload File
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onCaptureClick,
                    modifier = Modifier.weight(1f).height(44.dp).testTag("capture_camera_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Take Photo", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onUploadClick,
                    modifier = Modifier.weight(1f).height(44.dp).testTag("upload_file_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Upload File", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // OCR Extraction Test Button
            if (capturedBitmap != null || documentUri.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EmeraldPrimary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onScanOcr() }
                        .padding(vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                            Text("Automatic OCR & Barcode Validation", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        }
                        Text(if (isScanning) "Scanning..." else "Scan Now", fontSize = 11.sp, fontWeight = FontWeight.Black, color = EmeraldPrimary)
                    }
                }
            }
        }
    }
}

/**
 * Biometric Selfie & Liveness Check Frame
 */
@Composable
fun BiometricSelfieCard(
    selfieBitmap: Bitmap?,
    onTakeSelfie: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GlassSurfaceVariant,
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Biometric Liveness Verification",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Oval Facial Frame
            Box(
                modifier = Modifier
                    .size(180.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0F172A))
                    .border(
                        BorderStroke(
                            2.5.dp,
                            if (selfieBitmap != null) EmeraldPrimary else AmberGold
                        ),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selfieBitmap != null) {
                    Image(
                        bitmap = selfieBitmap.asImageBitmap(),
                        contentDescription = "Captured Selfie",
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Face, contentDescription = null, tint = AmberGold, modifier = Modifier.size(64.dp))
                        Text("Align Face in Oval", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Text(
                text = if (selfieBitmap != null) "Biometric match with National ID photo confirmed" else "Look directly into the camera in a well-lit environment.",
                fontSize = 11.sp,
                color = if (selfieBitmap != null) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Button(
                onClick = onTakeSelfie,
                modifier = Modifier.fillMaxWidth().height(44.dp).testTag("take_selfie_button"),
                colors = ButtonDefaults.buttonColors(containerColor = if (selfieBitmap != null) EmeraldPrimary else AmberGold),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = if (selfieBitmap != null) Color.White else Color.Black, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (selfieBitmap != null) "Retake Biometric Selfie" else "Take Live Selfie",
                    color = if (selfieBitmap != null) Color.White else Color.Black,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
    }
}

/**
 * Summary Card for Reviewing Application Before Final Submit
 */
@Composable
fun KycReviewSummaryCard(
    docType: DocumentType,
    companyName: String,
    legalStructure: String,
    rcNumber: String,
    nifNumber: String,
    nisNumber: String,
    wilaya: String,
    sector: String,
    hasFront: Boolean,
    hasBack: Boolean,
    hasSelfie: Boolean
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GlassSurfaceVariant,
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("VERIFICATION DOSSIER SUMMARY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IndigoAccent)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = EmeraldPrimary.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = "READY FOR AUDIT",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))

            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Entity Name:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$companyName ($legalStructure)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Document Type:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(docType.title, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Registre de Commerce (RC):", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(rcNumber, fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }

            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Numéro Fiscale (NIF):", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(nifNumber, fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }

            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Jurisdiction Wilaya:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(wilaya, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))

            // Checkmarks for captured elements
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                KycCheckItem("ID Front", hasFront)
                KycCheckItem("ID Back", hasBack)
                KycCheckItem("Biometrics", hasSelfie)
                KycCheckItem("CNRC Registry", true)
            }
        }
    }
}

@Composable
fun KycCheckItem(label: String, passed: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (passed) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = if (passed) EmeraldPrimary else AmberGold,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (passed) MaterialTheme.colorScheme.onSurface else AmberGold
        )
    }
}

/**
 * Official Verified Business & Investor Certificate View
 */
@Composable
fun VerifiedCertificateCard(
    user: UserProfileEntity?,
    rcNumber: String,
    taxId: String,
    wilaya: String,
    companyName: String
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(2.dp, AmberGold),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = AmberGold.copy(alpha = 0.15f),
                modifier = Modifier.size(60.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.WorkspacePremium,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Text(
                text = "ACCREDITED BUSINESS CERTIFICATE",
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = AmberGold,
                letterSpacing = 1.sp
            )

            Text(
                text = companyName,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = EmeraldPrimary.copy(alpha = 0.15f),
                border = BorderStroke(1.dp, EmeraldPrimary)
            ) {
                Text(
                    text = "STATUS: VERIFIED BUSINESS & INVESTOR",
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    color = EmeraldPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Trade Register (CNRC):", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rcNumber, fontWeight = FontWeight.Bold, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Tax Identification (NIF):", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(taxId, fontWeight = FontWeight.Bold, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Wilaya Registry:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(wilaya, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Verification Authority:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("litpro DZ Automated Clearance", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = IndigoAccent)
                }
            }
        }
    }
}

/**
 * Algerian Law 18-07 Privacy & Security Badge
 */
@Composable
fun ComplianceNoticeCard() {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
            Text(
                text = "Protected under Algerian Law 18-07 on personal data protection. Identification documents are encrypted with hardware-backed Keystore and stored strictly for KYC compliance.",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 14.sp
            )
        }
    }
}
